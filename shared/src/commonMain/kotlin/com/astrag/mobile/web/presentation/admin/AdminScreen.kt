package com.astrag.mobile.web.presentation.admin

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import com.astrag.mobile.web.domain.canGiveAdminTo
import com.astrag.mobile.web.domain.canRevokeAdminOf
import com.astrag.mobile.web.domain.model.AdminAuditEntry
import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.domain.model.Announcement
import com.astrag.mobile.web.domain.model.Workspace
import com.astrag.mobile.web.domain.roleDisplayName
import com.astrag.mobile.web.presentation.components.AppCard
import com.astrag.mobile.web.presentation.navigation.Localization
import com.astrag.mobile.web.presentation.dashboard.components.formatTimestamp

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
    maintenanceUntilMillis: Long = 0L,
    onSetMaintenanceMode: (Boolean, String, Long) -> Unit = { _, _, _ -> },
    onSetWorkspaceMaintenance: (String, Boolean, String, Long) -> Unit = { _, _, _, _ -> },
    primaryAdminEmail: String = "omer.f.ergun51@gmail.com",
    onSendAnnouncement: (String, String) -> Unit = { _, _ -> },
    activeTab: AdminTab = AdminTab.PERMISSIONS,
    onTabChange: (AdminTab) -> Unit = {},
    onUnbanUser: (String, String) -> Unit = { _, _ -> },
    workspaces: List<Workspace> = emptyList(),
    onAssignWorkspaceManager: (String, String) -> Unit = { _, _ -> }
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedUser by remember { mutableStateOf<User?>(null) }
    var selectedWorkspaceForRecovery by remember { mutableStateOf<Workspace?>(null) }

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

        // Üst sekme (chip) satırı kaldırıldı: admin bölümleri arasında geçiş artık sol menüdeki
        // "Yönetim Paneli" alt-menüsünden yapılıyor (bkz. MainLayout drawer sağ sütunu).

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

        AnimatedContent(
            targetState = activeTab,
            transitionSpec = {
                (fadeIn(animationSpec = tween(220, delayMillis = 90)) + slideInHorizontally(animationSpec = tween(220)) { if (targetState.ordinal > initialState.ordinal) it else -it })
                    .togetherWith(fadeOut(animationSpec = tween(90)) + slideOutHorizontally(animationSpec = tween(150)) { if (targetState.ordinal > initialState.ordinal) -it else it })
            },
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) { tab ->
            when (tab) {
                AdminTab.PERMISSIONS -> {
                    Column(modifier = Modifier.fillMaxSize()) {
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
                    }
                }
                AdminTab.MAINTENANCE -> {
                    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        val isPrimaryAdmin = currentUserEmail.equals(primaryAdminEmail, ignoreCase = true)
                        if (isPrimaryAdmin) {
                            var tempMsg by remember(maintenanceMessage) { mutableStateOf(maintenanceMessage) }
                            // Seçilen otomatik bitiş zamanı (epoch ms; 0 = süresiz). Aktif bakımın
                            // güncel değeriyle başlar, kullanıcı değiştirene kadar onunla senkron kalır.
                            var pendingEndAt by remember(maintenanceUntilMillis) { mutableStateOf(maintenanceUntilMillis) }
                            // Bakım moduna alırken doğrudan uygulama; önce onay pop-up'ı göster.
                            var showEnableConfirm by remember { mutableStateOf(false) }
                            var showEndTimePicker by remember { mutableStateOf(false) }
                            AppCard(
                                modifier = Modifier.fillMaxWidth(),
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
                                                    Localization.t("Sistem şu an bakım modundadır. Bypass ile giriş yaptınız.", lang)
                                                else 
                                                    Localization.t("Bakım modunu açarak birincil admin dışındakileri engelleyin.", lang),
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Switch(
                                            checked = isMaintenanceActive,
                                            onCheckedChange = { checked ->
                                                // Açarken onay iste; kapatma anında uygulanır (ve zamanlayıcı temizlenir).
                                                if (checked) showEnableConfirm = true
                                                else { onSetMaintenanceMode(false, tempMsg, 0L); pendingEndAt = 0L }
                                            }
                                        )
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    OutlinedTextField(
                                        value = tempMsg,
                                        onValueChange = { tempMsg = it },
                                        modifier = Modifier.fillMaxWidth(),
                                        placeholder = { Text(Localization.t("Bakım açıklaması veya tahmini süre...", lang)) },
                                        maxLines = 2,
                                        shape = RoundedCornerShape(8.dp),
                                        trailingIcon = {
                                            if (tempMsg != maintenanceMessage) {
                                                IconButton(onClick = { onSetMaintenanceMode(isMaintenanceActive, tempMsg, pendingEndAt) }) {
                                                    Icon(Icons.Default.Check, contentDescription = Localization.t("Güncelle", lang))
                                                }
                                            }
                                        }
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = if (pendingEndAt > 0L)
                                                Localization.t("Otomatik bitiş: ", lang) + formatTimestamp(pendingEndAt)
                                            else
                                                Localization.t("Bitiş zamanı yok (süresiz)", lang),
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (pendingEndAt > 0L) {
                                            IconButton(
                                                onClick = {
                                                    pendingEndAt = 0L
                                                    if (isMaintenanceActive) onSetMaintenanceMode(true, tempMsg, 0L)
                                                },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(Icons.Default.Close, contentDescription = Localization.t("Kaldır", lang))
                                            }
                                        }
                                        Button(
                                            onClick = { showEndTimePicker = true },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color(0xFF1E88E5),
                                                contentColor = Color.White
                                            ),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                                        ) {
                                            Text(
                                                text = Localization.t(if (pendingEndAt > 0L) "Süreyi Değiştir" else "Süre Belirle", lang),
                                                fontSize = 12.sp,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }

                            if (showEndTimePicker) {
                                MaintenanceEndTimePickerDialog(
                                    lang = lang,
                                    onConfirm = { millis ->
                                        pendingEndAt = millis
                                        showEndTimePicker = false
                                        if (isMaintenanceActive) onSetMaintenanceMode(true, tempMsg, millis)
                                    },
                                    onDismiss = { showEndTimePicker = false }
                                )
                            }

                            if (showEnableConfirm) {
                                AlertDialog(
                                    onDismissRequest = { showEnableConfirm = false },
                                    title = { Text(Localization.t("Bakım Modu", lang)) },
                                    text = {
                                        Column {
                                            Text(Localization.t(
                                                "Sistemi bakım moduna almak istediğinize emin misiniz? Birincil admin dışındaki tüm kullanıcılar engellenecek.",
                                                lang
                                            ))
                                            if (pendingEndAt > 0L) {
                                                Spacer(Modifier.height(8.dp))
                                                Text(
                                                    Localization.t("Otomatik bitiş: ", lang) + formatTimestamp(pendingEndAt),
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    },
                                    confirmButton = {
                                        TextButton(onClick = {
                                            onSetMaintenanceMode(true, tempMsg, pendingEndAt)
                                            showEnableConfirm = false
                                        }) { Text(Localization.t("Tamam", lang)) }
                                    },
                                    dismissButton = {
                                        TextButton(onClick = { showEnableConfirm = false }) {
                                            Text(Localization.t("İptal", lang))
                                        }
                                    }
                                )
                            }
                        }

                        // ── ŞANTİYE BAZLI BAKIM (tüm sistem adminlerine görünür) ──
                        // Global bakımdan bağımsız: seçilen şantiyenin ÜYELERİ engellenir; sistem
                        // adminleri ve o şantiyenin yöneticisi (boss/manager) giriş yapabilir.
                        Spacer(Modifier.height(if (isPrimaryAdmin) 20.dp else 4.dp))
                        Text(
                            text = Localization.t("Şantiye Bazlı Bakım Modu", lang),
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = Localization.t("Seçilen şantiyenin üyeleri engellenir; sistem adminleri ve şantiye yöneticisi giriş yapabilir.", lang),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp, bottom = 10.dp)
                        )

                        var pendingWs by remember { mutableStateOf<Workspace?>(null) }
                        var pendingWsMsg by remember { mutableStateOf("") }
                        var pendingWsEndAt by remember { mutableStateOf(0L) }
                        var showWsEndTimePicker by remember { mutableStateOf(false) }

                        if (workspaces.isEmpty()) {
                            Text(
                                text = Localization.t("Kayıtlı şantiye bulunmuyor.", lang),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            workspaces.forEach { ws ->
                                AppCard(
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                    accentColor = if (ws.maintenanceActive) Color(0xFFD32F2F) else Color(0xFF43A047)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(ws.name, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                            Text(
                                                text = if (ws.maintenanceActive)
                                                    Localization.t("Bakımda", lang) + (if (ws.maintenanceMessage.isNotBlank()) " — ${ws.maintenanceMessage}" else "") +
                                                        (if (ws.maintenanceUntil > 0L) " · " + Localization.t("Bitiş: ", lang) + formatTimestamp(ws.maintenanceUntil) else "")
                                                else Localization.t("Aktif", lang),
                                                fontSize = 11.sp,
                                                color = if (ws.maintenanceActive) Color(0xFFD32F2F) else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Switch(
                                            checked = ws.maintenanceActive,
                                            onCheckedChange = { checked ->
                                                // Açarken onay iste; kapatma anında uygulanır (zamanlayıcı temizlenir).
                                                if (checked) { pendingWs = ws; pendingWsMsg = ws.maintenanceMessage; pendingWsEndAt = 0L }
                                                else onSetWorkspaceMaintenance(ws.id, false, "", 0L)
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        val confirmWs = pendingWs
                        if (confirmWs != null) {
                            AlertDialog(
                                onDismissRequest = { pendingWs = null },
                                title = { Text(Localization.t("Şantiye Bakım Modu", lang) + ": " + confirmWs.name) },
                                text = {
                                    Column {
                                        Text(Localization.t(
                                            "Bu şantiyeyi bakım moduna almak istediğinize emin misiniz? Şantiye üyeleri (adminler ve yönetici hariç) engellenecek.",
                                            lang
                                        ))
                                        Spacer(Modifier.height(10.dp))
                                        OutlinedTextField(
                                            value = pendingWsMsg,
                                            onValueChange = { pendingWsMsg = it },
                                            modifier = Modifier.fillMaxWidth(),
                                            placeholder = { Text(Localization.t("Bakım açıklaması (opsiyonel)...", lang)) },
                                            maxLines = 2,
                                            shape = RoundedCornerShape(8.dp)
                                        )
                                        Spacer(Modifier.height(10.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = if (pendingWsEndAt > 0L)
                                                    Localization.t("Otomatik bitiş: ", lang) + formatTimestamp(pendingWsEndAt)
                                                else
                                                    Localization.t("Bitiş zamanı yok (süresiz)", lang),
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Button(
                                                onClick = { showWsEndTimePicker = true },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = Color(0xFF1E88E5),
                                                    contentColor = Color.White
                                                ),
                                                shape = RoundedCornerShape(8.dp),
                                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                                            ) {
                                                Text(
                                                    text = Localization.t(if (pendingWsEndAt > 0L) "Süreyi Değiştir" else "Süre Belirle", lang),
                                                    fontSize = 12.sp,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                },
                                confirmButton = {
                                    TextButton(onClick = {
                                        onSetWorkspaceMaintenance(confirmWs.id, true, pendingWsMsg, pendingWsEndAt)
                                        pendingWs = null
                                    }) { Text(Localization.t("Tamam", lang)) }
                                },
                                dismissButton = {
                                    TextButton(onClick = { pendingWs = null }) {
                                        Text(Localization.t("İptal", lang))
                                    }
                                }
                            )
                        }

                        if (showWsEndTimePicker) {
                            MaintenanceEndTimePickerDialog(
                                lang = lang,
                                onConfirm = { millis ->
                                    pendingWsEndAt = millis
                                    showWsEndTimePicker = false
                                },
                                onDismiss = { showWsEndTimePicker = false }
                            )
                        }
                    }
                }
                AdminTab.BROADCAST -> {
                    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        var announcementTitle by remember { mutableStateOf("") }
                        var announcementBody by remember { mutableStateOf("") }
                        AppCard(
                            modifier = Modifier.fillMaxWidth(),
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
                    }
                }
                AdminTab.UNBAN -> {
                    val bannedUsers = remember(users) {
                        users.flatMap { user ->
                            user.bannedWorkspaces.entries.map { entry ->
                                Triple(user, entry.key, entry.value)
                            }
                        }
                    }

                    if (bannedUsers.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = Localization.t("Engellenmiş çalışan bulunmuyor.", lang),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp
                            )
                        }
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(bannedUsers) { (user, wsId, reason) ->
                                AppCard(modifier = Modifier.fillMaxWidth(), accentColor = Color(0xFFC62828)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("${user.name} ${user.surname}".trim(), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                            Text(user.email, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Spacer(Modifier.height(4.dp))
                                            Text("${Localization.t("Engelli Şantiye ID", lang)}: $wsId", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFC62828))
                                            if (reason.isNotBlank()) {
                                                Text("${Localization.t("Atılma Sebebi", lang)}: $reason", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                        Button(
                                            onClick = { onUnbanUser(user.email, wsId) },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828), contentColor = Color.White),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(Localization.t("Engeli Kaldır", lang), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                AdminTab.RECOVERY -> {
                    if (workspaces.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = Localization.t("Kayıtlı şantiye bulunmuyor.", lang),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp
                            )
                        }
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(workspaces, key = { it.id }) { ws ->
                                val hasManager = users.any { u ->
                                    u.role == "manager" && u.approvedWorkspaceIds.split(",").contains(ws.id)
                                }
                                AppCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    accentColor = if (hasManager) Color(0xFF43A047) else Color(0xFFD32F2F)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(ws.name, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                            Text("ID: ${ws.id}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            if (!hasManager) {
                                                Spacer(Modifier.height(4.dp))
                                                Text(
                                                    text = "⚠️ " + Localization.t("SAHİPSİZ / YÖNETİCİSİZ", lang),
                                                    color = Color(0xFFD32F2F),
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 11.sp
                                                )
                                            } else {
                                                val managerName = users.firstOrNull { u ->
                                                    u.role == "manager" && u.approvedWorkspaceIds.split(",").contains(ws.id)
                                                }?.let { fullName(it) } ?: ""
                                                Spacer(Modifier.height(4.dp))
                                                Text(
                                                    text = Localization.t("Yönetici", lang) + ": $managerName",
                                                    color = Color(0xFF43A047),
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 11.sp
                                                )
                                            }
                                        }
                                        Button(
                                            onClick = { selectedWorkspaceForRecovery = ws },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = MaterialTheme.colorScheme.primary,
                                                contentColor = Color.White
                                            ),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(Localization.t("Yönetici Ata", lang), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                AdminTab.AUDIT_LOGS -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (auditLog.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = Localization.t("İşlem kaydı bulunmuyor.", lang),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 13.sp
                                )
                            }
                        } else {
                            LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(auditLog, key = { it.id }) { entry ->
                                    AppCard(modifier = Modifier.fillMaxWidth()) {
                                        Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                                            // Günlük kartlarında e-posta yerine "Ad Soyad (Rütbe)" göster;
                                            // kullanıcı listede yoksa (silinmiş vb.) e-postaya düş.
                                            val who: (String) -> String = { email ->
                                                val u = users.firstOrNull { it.email.equals(email, ignoreCase = true) }
                                                if (u != null) "${fullName(u)} (${roleDisplayName(u.role, lang)})" else email
                                            }
                                            val wsName: (String) -> String = { wsId ->
                                                workspaces.firstOrNull { it.id == wsId }?.name ?: wsId
                                            }
                                            val label = when (entry.action) {
                                                "role_change" -> "${who(entry.adminEmail)} → ${who(entry.targetEmail)}: ${roleDisplayName(entry.oldValue, lang)} → ${roleDisplayName(entry.newValue, lang)}"
                                                "admin_grant" -> "${who(entry.adminEmail)} → ${who(entry.targetEmail)}: ${Localization.t("admin verildi", lang)}"
                                                "admin_revoke" -> "${who(entry.adminEmail)} → ${who(entry.targetEmail)}: ${Localization.t("admin alındı", lang)}"
                                                "maintenance_enable" -> "${who(entry.adminEmail)}: ${Localization.t("bakım modu açıldı", lang)}"
                                                "maintenance_disable" -> "${who(entry.adminEmail)}: ${Localization.t("bakım modu kapatıldı", lang)}"
                                                "user_unban" -> "${who(entry.adminEmail)}: ${who(entry.targetEmail)} ${Localization.t("şantiye engeli kaldırıldı", lang)} (${entry.oldValue})"
                                                "broadcast_send" -> "${who(entry.adminEmail)}: ${Localization.t("duyuru gönderildi", lang)} (${entry.newValue})"
                                                "ws_maintenance_enable" -> "${who(entry.adminEmail)}: '${wsName(entry.targetEmail)}' ${Localization.t("şantiyesi bakıma alındı", lang)}"
                                                "ws_maintenance_disable" -> "${who(entry.adminEmail)}: '${wsName(entry.targetEmail)}' ${Localization.t("şantiyesi bakımdan çıkarıldı", lang)}"
                                                "primary_transfer" -> "${who(entry.oldValue)} → ${who(entry.newValue)}: ${Localization.t("ana adminlik devredildi", lang)}"
                                                "workspace_recover" -> {
                                                    val newWs = entry.newValue.substringAfter("ws:").substringBefore(",")
                                                    "${who(entry.adminEmail)}: ${who(entry.targetEmail)} ${Localization.t("şantiyesine yönetici olarak atandı", lang)} ($newWs)"
                                                }
                                                else -> "${who(entry.adminEmail)} → ${who(entry.targetEmail)}: ${entry.action}"
                                            }
                                            Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                                            Spacer(Modifier.height(6.dp))
                                            Text(
                                                text = formatTimestamp(entry.timestampMillis),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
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
                            enabled = canRevokeAdminOf(currentUserEmail, target.email, primaryAdminEmail) && (target.isAdmin || canGiveAdminTo(target.role)),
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

    val recoveryTarget = selectedWorkspaceForRecovery
    if (recoveryTarget != null) {
        var recoverySearchQuery by remember { mutableStateOf("") }
        val candidateUsers = remember(users, recoverySearchQuery) {
            users.filter { !it.isAdmin }.filter {
                if (recoverySearchQuery.isBlank()) true
                else {
                    fullName(it).contains(recoverySearchQuery, ignoreCase = true) ||
                        it.email.contains(recoverySearchQuery, ignoreCase = true)
                }
            }
        }
        AlertDialog(
            onDismissRequest = { selectedWorkspaceForRecovery = null },
            title = { Text(Localization.t("Yönetici Ata", lang) + ": " + recoveryTarget.name) },
            text = {
                Column(modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp)) {
                    OutlinedTextField(
                        value = recoverySearchQuery,
                        onValueChange = { recoverySearchQuery = it },
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        placeholder = { Text(Localization.t("İsim veya E-posta ile ara...", lang)) },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        shape = RoundedCornerShape(8.dp)
                    )
                    if (candidateUsers.isEmpty()) {
                        Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                            Text(Localization.t("Aday kullanıcı bulunamadı.", lang), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(candidateUsers, key = { it.email }) { user ->
                                AppCard(
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        onAssignWorkspaceManager(user.email, recoveryTarget.id)
                                        selectedWorkspaceForRecovery = null
                                    }
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(8.dp)) {
                                        Text(fullName(user), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        Text(user.email, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedWorkspaceForRecovery = null }) {
                    Text(Localization.t("Kapat", lang))
                }
            }
        )
    }
}
