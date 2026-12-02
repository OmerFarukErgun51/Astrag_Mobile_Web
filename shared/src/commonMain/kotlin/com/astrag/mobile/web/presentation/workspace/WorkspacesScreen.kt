package com.astrag.mobile.web.presentation.workspace

import com.astrag.mobile.web.domain.isPendingInWorkspace
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.draw.clip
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
import com.astrag.mobile.web.domain.model.Workspace
import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.presentation.components.AppCard
import com.astrag.mobile.web.presentation.dashboard.components.formatTimestamp
import com.astrag.mobile.web.presentation.navigation.Localization
import com.astrag.mobile.web.domain.canManageWorkers

private fun roleName(role: String): String = when (role) {
    "boss" -> "Müdür"
    "manager" -> "Yönetici"
    "hr" -> "İK"
    "foreman" -> "Formen"
    "engineer" -> "Mühendis"
    "worker" -> "İşçi"
    else -> "Atanmadı"
}

private fun fullName(person: User): String = "${person.name} ${person.surname}".trim()

/** Yeni davet kodu üretir (repo ile aynı biçim): CNST-1234A. Kod sızarsa yenilemek için. */
private fun generateInviteCode(): String = "CNST-${(1000..9999).random()}${('A'..'Z').random()}"

private fun roleRank(role: String): Int = when (role) {
    "boss" -> 6
    "manager" -> 5
    "hr" -> 4
    "engineer" -> 3
    "foreman" -> 2
    "worker" -> 1
    else -> 0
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

@Composable
fun rememberWorkspacesViewModel(user: User, workspaces: List<Workspace>): WorkspacesViewModel {
    val viewModel = remember(user) { WorkspacesViewModel(user) }
    LaunchedEffect(viewModel, workspaces) {
        viewModel.updateWorkspaces(workspaces)
    }
    return viewModel
}

@Composable
fun WorkspacesScreen(
    user: User,
    lang: String,
    workspaces: List<Workspace>,
    allUsers: List<User>,
    onCreateWorkspace: (String) -> Unit,
    onDeleteWorkspace: (String) -> Unit,
    onAddUserToWorkspace: (User, String, String, String) -> Unit, // (user, workspaceId, role, note)
    onRemoveUserFromWorkspace: (User, String, String) -> Unit, // (user, workspaceId, reason)
    getRemovalReason: (String, (String?) -> Unit) -> Unit = { _, onResult -> onResult(null) },
    onApproveUser: (User, String, String) -> Unit, // (user, role, workspaceId)
    onUpdateWorkspace: (String, String, String) -> Unit = { _, _, _ -> } // (id, name, inviteCode)
) {
    val viewModel = rememberWorkspacesViewModel(user, workspaces)
    val state by viewModel.uiState.collectAsState()

    // Müdür + Yönetici: şantiye kur/sil/düzenle + çalışan ekle yetkisi.
    val isManager = user.role == "manager" || user.role == "boss"

    if (state.activeWorkspace != null) {
        WorkspaceDetailCatalog(
            workspace = state.activeWorkspace!!,
            workspaces = workspaces,
            user = user,
            lang = lang,
            allUsers = allUsers,
            isManager = isManager,
            onBack = { viewModel.selectWorkspaceForDetail(null) },
            onAddUserToWorkspace = onAddUserToWorkspace,
            onRemoveUserFromWorkspace = onRemoveUserFromWorkspace,
            getRemovalReason = getRemovalReason,
            onApproveUser = onApproveUser,
            onUpdateWorkspace = onUpdateWorkspace
        )
    } else {
        WorkspacesList(
            workspaces = state.visibleWorkspaces,
            allUsers = allUsers,
            lang = lang,
            canCreate = isManager, // Şantiye ekle/sil yalnız yönetici
            user = user,
            onCreateWorkspace = onCreateWorkspace,
            onDeleteWorkspace = onDeleteWorkspace,
            onSelect = { viewModel.selectWorkspaceForDetail(it) }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WorkspacesList(
    workspaces: List<Workspace>,
    allUsers: List<User>,
    lang: String,
    canCreate: Boolean, // Şantiye ekle/sil yalnız yönetici
    user: User,
    onCreateWorkspace: (String) -> Unit,
    onDeleteWorkspace: (String) -> Unit,
    onSelect: (Workspace) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var showCreateDialog by remember { mutableStateOf(false) }
    var newWorkspaceName by remember { mutableStateOf("") }
    var showSlashWarning by remember { mutableStateOf(false) }
    var workspaceToDelete by remember { mutableStateOf<Workspace?>(null) }
    var unauthorizedWorkspace by remember { mutableStateOf<Workspace?>(null) }

    if (unauthorizedWorkspace != null) {
        AlertDialog(
            onDismissRequest = { unauthorizedWorkspace = null },
            title = { Text(Localization.t("Erişim Yok", lang), fontWeight = FontWeight.Bold) },
            text = { Text(Localization.t("Bu şantiyeye erişim yetkiniz bulunmamaktadır. Lütfen müdürünüzle iletişime geçin.", lang)) },
            confirmButton = {
                Button(onClick = { unauthorizedWorkspace = null }) { Text(Localization.t("Tamam", lang)) }
            }
        )
    }

    // "/" ve "\" yol ayıracıdır → şantiye adında yasak.
    val nameHasSlash = newWorkspaceName.contains("/") || newWorkspaceName.contains("\\")

    // Uyarı popup'ı: adda slash varken "Ekle"ye basılırsa.
    if (showSlashWarning) {
        AlertDialog(
            onDismissRequest = { showSlashWarning = false },
            title = { Text(Localization.t("Geçersiz Şantiye Adı", lang), fontWeight = FontWeight.Bold) },
            text = { Text(Localization.t("Şantiye adında \"/\" veya \"\\\" kullanılamaz. Lütfen bu karakterleri kaldırın.", lang)) },
            confirmButton = {
                Button(onClick = { showSlashWarning = false }) {
                    Text(Localization.t("Tamam", lang))
                }
            }
        )
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text(Localization.t("Yeni Şantiye Ekle", lang), fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newWorkspaceName,
                    onValueChange = { newWorkspaceName = it },
                    label = { Text(Localization.t("Şantiye Adı", lang)) },
                    singleLine = true,
                    isError = nameHasSlash,
                    supportingText = {
                        Text(
                            text = if (nameHasSlash)
                                Localization.t("\"/\" veya \"\\\" kullanılamaz.", lang)
                            else
                                Localization.t("\"/\" ve \"\\\" kullanılamaz.", lang),
                            color = if (nameHasSlash) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        when {
                            newWorkspaceName.isBlank() -> {}
                            // Slash varsa EKLEME; uyarı popup'ı göster.
                            nameHasSlash -> showSlashWarning = true
                            else -> {
                                onCreateWorkspace(newWorkspaceName.trim())
                                newWorkspaceName = ""
                                showCreateDialog = false
                            }
                        }
                    }
                ) {
                    Text(Localization.t("Ekle", lang))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text(Localization.t("İptal", lang))
                }
            }
        )
    }

    if (workspaceToDelete != null) {
        AlertDialog(
            onDismissRequest = { workspaceToDelete = null },
            title = { Text(Localization.t("Şantiyeyi Sil", lang), fontWeight = FontWeight.Bold) },
            text = { Text("${workspaceToDelete!!.name} ${Localization.t("şantiyesini silmek istediğinize emin misiniz? Bu işlem geri alınamaz.", lang)}") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        onDeleteWorkspace(workspaceToDelete!!.id)
                        workspaceToDelete = null
                    }
                ) {
                    Text(Localization.t("Sil", lang))
                }
            },
            dismissButton = {
                TextButton(onClick = { workspaceToDelete = null }) {
                    Text(Localization.t("İptal", lang))
                }
            }
        )
    }

    val filtered = remember(workspaces, searchQuery) {
        workspaces.filter {
            it.name.contains(searchQuery, ignoreCase = true) ||
                it.inviteCode.contains(searchQuery, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = Localization.t("Şantiyeler", lang),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            // Yeni şantiye ekle yalnız yönetici (mühendis/İK ekleyemez).
            if (canCreate) {
                Button(
                    onClick = { showCreateDialog = true },
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add")
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(Localization.t("Yeni Şantiye", lang), fontSize = 13.sp)
                }
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text(Localization.t("Şantiye veya Davet Kodu Ara...", lang), fontSize = 14.sp) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            shape = RoundedCornerShape(8.dp)
        )

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = Localization.t("Kayıtlı şantiye bulunamadı.", lang),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(filtered, key = { it.id }) { ws ->
                    val wsUsers = remember(allUsers, ws.id, user.email) {
                        allUsers.filter {
                            it.workspaceIds.split(",").contains(ws.id) &&
                                    !it.email.equals(user.email, ignoreCase = true)
                        }
                    }
                    
                    val pendingCount = remember(wsUsers, ws.id) {
                        wsUsers.count {
                            val ids = it.workspaceIds.split(",")
                            val appIds = it.approvedWorkspaceIds.split(",")
                            ids.contains(ws.id) && !appIds.contains(ws.id)
                        }
                    }
                    
                    val approvedCount = remember(wsUsers, ws.id, user.role) {
                        val visibleRoleCats = listOf("manager", "hr", "engineer", "foreman")
                            .filter { roleRank(it) < roleRank(user.role) }
                        wsUsers.count {
                            it.approvedWorkspaceIds.split(",").contains(ws.id) &&
                                    it.role in visibleRoleCats
                        }
                    }
                    
                    val workerCount = pendingCount + approvedCount
                    val isAuthorized = user.role == "boss" ||
                        user.approvedWorkspaceIds.split(",").contains(ws.id)
                    AppCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (isAuthorized) onSelect(ws) else unauthorizedWorkspace = ws
                            }
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ws.name,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "${Localization.t("Davet Kodu", lang)}: ${ws.inviteCode}",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "${Localization.t("Çalışan Sayısı", lang)}: $workerCount",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                // Silme yalnız yönetici.
                                if (canCreate) {
                                    IconButton(onClick = { workspaceToDelete = ws }) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "Delete",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                            // Sağ üst: onay bekleyen çalışan uyarı rozeti.
                            if (pendingCount > 0) {
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .background(Color(0xFFFF7043), RoundedCornerShape(10.dp))
                                        .padding(horizontal = 7.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Notifications,
                                        contentDescription = "Onay bekleyen çalışan",
                                        tint = Color.White,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = "$pendingCount",
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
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

@Composable
private fun WorkspaceDetailCatalog(
    workspace: Workspace,
    workspaces: List<Workspace>,
    user: User,
    lang: String,
    allUsers: List<User>,
    isManager: Boolean,
    onBack: () -> Unit,
    onAddUserToWorkspace: (User, String, String, String) -> Unit,
    onRemoveUserFromWorkspace: (User, String, String) -> Unit,
    getRemovalReason: (String, (String?) -> Unit) -> Unit = { _, onResult -> onResult(null) },
    onApproveUser: (User, String, String) -> Unit,
    onUpdateWorkspace: (String, String, String) -> Unit = { _, _, _ -> }
) {
    var searchQuery by remember { mutableStateOf("") }
    var showAddUserDialog by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }

    // Şantiye adı + davet kodu düzenleme dialog'u (yalnız yönetici).
    if (showEditDialog) {
        var editName by remember { mutableStateOf(workspace.name) }
        var editCode by remember { mutableStateOf(workspace.inviteCode) }
        val editHasSlash = editName.contains("/") || editName.contains("\\")
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text(Localization.t("Şantiyeyi Düzenle", lang), fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    OutlinedTextField(
                        value = editName,
                        onValueChange = { editName = it },
                        label = { Text(Localization.t("Şantiye Adı", lang)) },
                        singleLine = true,
                        isError = editHasSlash,
                        supportingText = {
                            if (editHasSlash) Text(
                                Localization.t("\"/\" veya \"\\\" kullanılamaz.", lang),
                                color = MaterialTheme.colorScheme.error
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = editCode,
                        onValueChange = { editCode = it },
                        label = { Text(Localization.t("Davet Kodu", lang)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    // Kod sızdıysa: tek tıkla yeni kod üret (Kaydet ile geçerli olur → eski kod ölür).
                    OutlinedButton(
                        onClick = { editCode = generateInviteCode() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(Localization.t("Yeni Kod Üret (kod sızdıysa)", lang), fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (editName.isNotBlank() && editCode.isNotBlank() && !editHasSlash) {
                            onUpdateWorkspace(workspace.id, editName.trim(), editCode.trim())
                            showEditDialog = false
                        }
                    }
                ) {
                    Text(Localization.t("Kaydet", lang))
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) {
                    Text(Localization.t("İptal", lang))
                }
            }
        )
    }

    // Bu şantiyeye kayıtlı kullanıcılar — KENDİNİ listede gösterme (kimse kendini onaylayamaz/yönetemez).
    val workspaceUsers = remember(allUsers, workspace.id, user.email) {
        allUsers.filter {
            it.workspaceIds.split(",").contains(workspace.id) &&
                !it.email.equals(user.email, ignoreCase = true)
        }
    }

    val filtered = remember(workspaceUsers, searchQuery) {
        workspaceUsers.filter { p ->
            fullName(p).contains(searchQuery, ignoreCase = true) ||
                p.email.contains(searchQuery, ignoreCase = true) ||
                p.shortId.contains(searchQuery, ignoreCase = true) ||
                roleName(p.role).contains(searchQuery, ignoreCase = true)
        }
    }

    val pending = remember(filtered, workspace.id) {
        filtered.filter {
            val ids = it.workspaceIds.split(",")
            val appIds = it.approvedWorkspaceIds.split(",")
            ids.contains(workspace.id) && !appIds.contains(workspace.id)
        }
    }
    val approved = remember(filtered, workspace.id) {
        filtered.filter {
            it.approvedWorkspaceIds.split(",").contains(workspace.id)
        }
    }

    // Yalnız KENDİNDEN DÜŞÜK rütbe kategorileri görünür.
    // → Yönetici, "Yönetici" kategorisini GÖRMEZ (başka yöneticiye karışamaz).
    // → Müdür (rütbe 6), "Yönetici"yi görür ve yönetir.
    val visibleRoleCats = remember(user.role) {
        listOf("manager", "hr", "engineer", "foreman")
            .filter { roleRank(it) < roleRank(user.role) }
    }
    val tabs = remember(pending, visibleRoleCats, user.role) {
        buildList {
            // KÖK NEDEN: "Onay Bekleyen" sekmesi eskiden yalnız "pending.isNotEmpty()" ile
            // gösteriliyordu — kimin onay YAPMAYA yetkili olduğuna hiç bakmıyordu. Formen (hatta
            // İşçi) bir şantiyenin onaylı üyesiyse bu sekmeyi görüp aşağıdaki PersonCard'daki rol
            // atama arayüzünü kullanabiliyordu; RolePermissions.canManageWorkers'a göre onay
            // yetkisi yalnız boss/manager/hr/engineer'da olmalıydı.
            if (pending.isNotEmpty() && canManageWorkers(user.role)) add("pending")
            addAll(visibleRoleCats)
        }
    }
    var selectedCat by remember { mutableStateOf("") }
    val activeCat = if (selectedCat in tabs) selectedCat else (tabs.firstOrNull() ?: "")
    val shown = remember(activeCat, pending, approved) {
        when (activeCat) {
            "pending" -> pending
            "" -> emptyList()
            else -> approved.filter { it.role == activeCat }
        }
    }

    if (showAddUserDialog) {
        AddUserToWorkspaceDialog(
            workspaceId = workspace.id,
            workspaces = workspaces,
            allUsers = allUsers,
            lang = lang,
            currentUser = user,
            onDismiss = { showAddUserDialog = false },
            onAdd = onAddUserToWorkspace
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Detay Üst Başlık
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back")
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = workspace.name,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${Localization.t("Davet Kodu", lang)}: ${workspace.inviteCode}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (isManager) {
                        // Ad + davet kodu düzenle (satır içi küçük kalem — üst satır ferah kalır).
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Şantiyeyi Düzenle",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { showEditDialog = true }
                        )
                    }
                }
            }
            if (isManager) {
                Button(
                    onClick = { showAddUserDialog = true },
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add User")
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(Localization.t("Çalışan Ekle", lang), fontSize = 12.sp)
                }
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text(Localization.t("Çalışan Ara...", lang), fontSize = 14.sp) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            shape = RoundedCornerShape(8.dp)
        )

        // Kategori sekme şeridi (yatay kaydırmalı)
        if (tabs.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                tabs.forEach { cat ->
                    val label = if (cat == "pending") Localization.t("Onay Bekleyen", lang) else roleName(cat)
                    val color = if (cat == "pending") Color(0xFFFF7043) else roleColor(cat)
                    val count = if (cat == "pending") pending.size else approved.count { it.role == cat }
                    CategoryChip(label, count, color, selected = cat == activeCat) { selectedCat = cat }
                }
            }
        }

        if (shown.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (workspaceUsers.isEmpty())
                        Localization.t("Şantiyede kayıtlı çalışan yok.", lang)
                    else if (searchQuery.isNotBlank())
                        Localization.t("Aranan kriterlere uygun çalışan bulunamadı.", lang)
                    else Localization.t("Bu kategoride çalışan yok.", lang),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 14.sp
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(shown, key = { it.email }) { person ->
                    PersonCard(
                        person = person,
                        currentUser = user,
                        workspaceId = workspace.id,
                        lang = lang,
                        getRemovalReason = getRemovalReason,
                        onApprove = { u, r -> onApproveUser(u, r, workspace.id) },
                        onRemove = { u, reason -> onRemoveUserFromWorkspace(u, workspace.id, reason) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryChip(label: String, count: Int, color: Color, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) color.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surface)
            .border(1.dp, if (selected) color else MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(
            text = "$label ($count)",
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) color else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun PersonCard(
    person: User,
    currentUser: User,
    workspaceId: String,
    lang: String,
    getRemovalReason: (String, (String?) -> Unit) -> Unit = { _, onResult -> onResult(null) },
    onApprove: (User, String) -> Unit,
    onRemove: (User, String) -> Unit
) {
    val isPending = isPendingInWorkspace(person, workspaceId)
    var showConfirm by remember { mutableStateOf(false) }
    var selectedRole by remember { mutableStateOf<String?>(null) }
    var removeReason by remember { mutableStateOf("") }

    // KÖK NEDEN: burası eskiden "kendinden düşük rütbe" (roleRank <) diye kendi ayrı mantığını
    // uyguluyordu — bu, "hangi rolün hangi rolleri atayabileceği" kararını RolePermissions.kt'deki
    // TEK doğru kaynaktan (assignableRolesFor) ayırıp kopyalıyordu ve formen için YANLIŞLIKLA
    // "işçi" atamasına izin veriyordu (formen'in assignableRolesFor'da hiç karşılığı yok —
    // onay yetkisi olmamalı). Artık tek kaynağa uyuyor: formen için bu liste boş döner, PersonCard
    // aşağıdaki "isPending && assignable.isNotEmpty()" kontrolüyle onay arayüzünü hiç göstermez.
    val assignable = remember(currentUser.role) {
        com.astrag.mobile.web.domain.assignableRolesFor(currentUser.role)
            .map { it to roleName(it) }
    }

    if (showConfirm) {
        AlertDialog(
            onDismissRequest = { showConfirm = false; removeReason = "" },
            title = { Text(Localization.t("Şantiyeden Çıkar", lang), fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("${fullName(person)} ${Localization.t("isimli çalışanı şantiyeden çıkarmak istediğinize emin misiniz?", lang)}")
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = Localization.t("Üzerindeki aktif görevler varsa otomatik olarak atanmamış duruma düşecek.", lang),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = removeReason,
                        onValueChange = { removeReason = it },
                        label = { Text(Localization.t("Atılma Nedeni (opsiyonel)", lang)) },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        showConfirm = false
                        onRemove(person, removeReason.trim())
                        removeReason = ""
                    }
                ) {
                    Text(Localization.t("Kaldır", lang))
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirm = false; removeReason = "" }) {
                    Text(Localization.t("İptal", lang))
                }
            }
        )
    }

    AppCard(
        modifier = Modifier.fillMaxWidth(),
        accentColor = if (isPending) Color(0xFFFFA726) else null
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = fullName(person),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (isPending) {
                    Box(
                        modifier = Modifier
                            .background(Color(0xFFFFA726).copy(alpha = 0.18f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = Localization.t("Onay bekliyor", lang),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFFFA726)
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = roleName(person.role),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                // Sadece yöneticiler veya kendinden düşük yetkidekileri silebilir/çıkarabilir
                if (roleRank(currentUser.role) > roleRank(person.role)) {
                    IconButton(onClick = { showConfirm = true }) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Remove",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            InfoRow(label = Localization.t("Gmail", lang), value = person.email)
            if (person.phone.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                InfoRow(label = Localization.t("Telefon", lang), value = person.phone)
            }
            // Bu şantiyeye KATILDIĞI tarih/saat (uygulamaya ilk kayıt tarihi değil — bkz. person.createdAt,
            // o Çalışanlar sekmesinde ayrıca gösteriliyor).
            val joinedAtMillis = person.workspaceJoinedAt[workspaceId]
            if (joinedAtMillis != null && joinedAtMillis > 0L) {
                Spacer(modifier = Modifier.height(4.dp))
                InfoRow(label = Localization.t("Şantiyeye Katılım Tarihi", lang), value = formatTimestamp(joinedAtMillis))
            } else if (person.createdAt.isNotBlank()) {
                // Eski kayıt: bu şantiye için katılım damgası yok — kayıt tarihine düş.
                Spacer(modifier = Modifier.height(4.dp))
                InfoRow(label = Localization.t("Kayıt Tarihi", lang), value = person.createdAt)
            }
            if (person.shortId.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                InfoRow(label = Localization.t("ID", lang), value = person.shortId)
            }

            val banReason = remember(person, workspaceId) {
                com.astrag.mobile.web.domain.banReasonFor(person, workspaceId)
            }
            if (isPending && banReason != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFFFEBEE), RoundedCornerShape(8.dp))
                        .border(1.dp, Color(0xFFEF5350), RoundedCornerShape(8.dp))
                        .padding(10.dp)
                ) {
                    Column {
                        Text(
                            text = "⚠️ ${Localization.t("Bu kişi bu şantiyeden daha önce çıkarıldı", lang)}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFC62828)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${Localization.t("Sebep", lang)}: $banReason",
                            fontSize = 12.sp,
                            color = Color(0xFFC62828)
                        )
                    }
                }
            }

            // Bu kişi daha önce Çalışanlardan TAMAMEN silinmiş miydi? (bkz. WorkersScreen'deki
            // "Kullanıcıyı Sil" — hesap izi kalmadığı için gerekçe ayrı bir koleksiyondan okunur.)
            var fullRemovalReason by remember(person.email) { mutableStateOf<String?>(null) }
            LaunchedEffect(person.email) {
                getRemovalReason(person.email) { fullRemovalReason = it }
            }
            if (isPending && fullRemovalReason != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFFFEBEE), RoundedCornerShape(8.dp))
                        .border(1.dp, Color(0xFFEF5350), RoundedCornerShape(8.dp))
                        .padding(10.dp)
                ) {
                    Column {
                        Text(
                            text = "⚠️ ${Localization.t("Bu kişi daha önce Çalışanlardan tamamen silindi", lang)}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFC62828)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${Localization.t("Sebep", lang)}: $fullRemovalReason",
                            fontSize = 12.sp,
                            color = Color(0xFFC62828)
                        )
                    }
                }
            }

            if (isPending && assignable.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = Localization.t("Rol ata ve onayla:", lang),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    assignable.chunked(2).forEach { rowRoles ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            rowRoles.forEach { (roleKey, roleLabel) ->
                                val isSel = roleKey == selectedRole
                                Button(
                                    onClick = { selectedRole = roleKey },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isSel) MaterialTheme.colorScheme.primary else Color(0xFF37474F)
                                    ),
                                    contentPadding = PaddingValues(vertical = 8.dp)
                                ) {
                                    Text(roleLabel, fontSize = 12.sp, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal)
                                }
                            }
                            if (rowRoles.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = { selectedRole?.let { onApprove(person, it) } },
                    enabled = selectedRole != null,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
                ) {
                    Text(Localization.t("Onayla ve Gruba Al", lang), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun AddUserToWorkspaceDialog(
    workspaceId: String,
    workspaces: List<Workspace>,
    allUsers: List<User>,
    lang: String,
    currentUser: User,
    onDismiss: () -> Unit,
    onAdd: (User, String, String, String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    // Şantiye ID → ad (aday zaten başka bir şantiyede kayıtlıysa onu göstermek için)
    val wsName = remember(workspaces) { workspaces.associate { it.id to it.name } }
    fun currentWorkspaceNames(u: User): List<String> =
        u.workspaceIds.split(",").filter { it.isNotBlank() }.mapNotNull { wsName[it] }

    // Boşta olan (workspaceId'si olmayan veya pending/approved fark etmeksizin bu şantiyede olmayan)
    // ve yönetici olmayan kullanıcılar listesi
    // Yönetici (manager) rolü genel olarak listeden hariç tutulur — ama Müdür (boss) başka bir
    // şantiyeye zaten var olan bir yöneticiyi ekleyebilmeli (RolePermissions.assignableRolesFor("boss")
    // zaten "manager" rolünü Müdür'ün atayabileceği roller arasında sayıyor).
    val assignableUsers = remember(allUsers, workspaceId, currentUser.role) {
        allUsers.filter {
            !it.workspaceIds.split(",").contains(workspaceId) &&
                it.role != "boss" &&
                (it.role != "manager" || currentUser.role == "boss")
        }
    }

    val filtered = remember(assignableUsers, searchQuery) {
        assignableUsers.filter {
            fullName(it).contains(searchQuery, ignoreCase = true) ||
                it.email.contains(searchQuery, ignoreCase = true)
        }
    }

    var selectedUser by remember { mutableStateOf<User?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Localization.t("Çalışan Ekle", lang), fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp)) {
                if (selectedUser == null) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(Localization.t("İsim veya E-posta ara...", lang)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    if (filtered.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = Localization.t("Eklenecek çalışan yok (herkes bu şantiyede olabilir).", lang),
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 4.dp)
                    ) {
                        items(filtered) { u ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedUser = u },
                                shape = RoundedCornerShape(10.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        // Avatar Circle with Initials
                                        val initials = (u.name.firstOrNull()?.toString() ?: "") + (u.surname.firstOrNull()?.toString() ?: "")
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(CircleShape)
                                                .background(roleColor(u.role).copy(alpha = 0.15f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = initials.uppercase(),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = roleColor(u.role)
                                            )
                                        }
                                        Column {
                                            Text(
                                                text = fullName(u),
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = u.email,
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            // Zaten kayıtlı olduğu şantiye(ler) — bu kişi bir başka
                                            // şantiyeden ekleniyorsa yönetici görsün.
                                            val existingWs = currentWorkspaceNames(u)
                                            if (existingWs.isNotEmpty()) {
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                    text = "${Localization.t("Kayıtlı şantiye", lang)}: ${existingWs.joinToString(", ")}",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                    
                                    // Role Badge Card
                                    Box(
                                        modifier = Modifier
                                            .background(roleColor(u.role).copy(alpha = 0.12f), RoundedCornerShape(6.dp))
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = roleName(u.role),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = roleColor(u.role)
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        text = "${Localization.t("Seçilen Çalışan", lang)}: ${fullName(selectedUser!!)}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    // RÜTBE DEĞİŞMEZ: kişi sistemdeki mevcut rütbesiyle şantiyeye eklenir.
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${Localization.t("Rütbe", lang)}: ", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Box(
                            modifier = Modifier
                                .background(roleColor(selectedUser!!.role).copy(alpha = 0.12f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = roleName(selectedUser!!.role),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = roleColor(selectedUser!!.role)
                            )
                        }
                    }
                    val selectedExistingWs = currentWorkspaceNames(selectedUser!!)
                    if (selectedExistingWs.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${Localization.t("Kayıtlı şantiye", lang)}: ",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                selectedExistingWs.joinToString(", "),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = Localization.t("Mevcut rütbesiyle eklenir; rütbe değiştirilemez.", lang),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text(Localization.t("Not (opsiyonel)", lang)) },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                }
            }
        },
        confirmButton = {
            if (selectedUser != null) {
                Button(
                    onClick = {
                        // Kişinin MEVCUT rütbesiyle ekle (değiştirme yok).
                        onAdd(selectedUser!!, workspaceId, selectedUser!!.role, note.trim())
                        note = ""
                        onDismiss()
                    }
                ) {
                    Text(Localization.t("Ekle", lang))
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    if (selectedUser != null) {
                        selectedUser = null
                    } else {
                        onDismiss()
                    }
                }
            ) {
                Text(if (selectedUser != null) Localization.t("Geri", lang) else Localization.t("İptal", lang))
            }
        }
    )
}

@Composable
private fun InfoRow(label: String, value: String) {
    // KÖK NEDEN: Row sınırsız genişlikte ölçüldüğü için (fillMaxWidth/weight yoktu), İngilizce
    // çeviri Türkçe orijinalinden uzun geldiğinde (ör. "Şantiyeye Katılım Tarihi" -> daha uzun bir
    // İngilizce karşılık + saat damgası) satır kartın sağından taşıp kırpılıyordu. value alanına
    // weight verilip Row genişliğe sabitlenince, sığmayan metin ikinci satıra sarılır — taşmaz.
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(text = "$label: ", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = value,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
    }
}
