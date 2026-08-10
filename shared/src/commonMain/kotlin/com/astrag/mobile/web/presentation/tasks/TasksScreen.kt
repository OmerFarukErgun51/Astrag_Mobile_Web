package com.astrag.mobile.web.presentation.tasks

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.data.TasksRepository
import com.astrag.mobile.web.data.rememberTasksRepository
import com.astrag.mobile.web.domain.model.Task
import com.astrag.mobile.web.domain.model.TaskCategory
import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.presentation.dashboard.components.currentDate
import com.astrag.mobile.web.presentation.navigation.Localization
import com.astrag.mobile.web.presentation.receipts.rememberReceiptScanner

// ════════════════════════════════════════════════════════════════════════════
// Yardımcı fonksiyonlar
// ════════════════════════════════════════════════════════════════════════════

internal fun priorityColor(p: String): Color = when (p) {
    "low"    -> Color(0xFF388E3C)
    "medium" -> Color(0xFFF57C00)
    "high"   -> Color(0xFFD32F2F)
    "urgent" -> Color(0xFF6A1A9A)
    else     -> Color(0xFF757575)
}

internal fun priorityLabel(p: String): String = when (p) {
    "low"    -> "Düşük"
    "medium" -> "Orta"
    "high"   -> "Yüksek"
    "urgent" -> "Acil"
    else     -> p
}

internal fun statusLabel(s: String): String = when (s) {
    "pending"     -> "Beklemede"
    "in_progress" -> "Devam Ediyor"
    "blocked"     -> "Sorun Bildirildi"
    "review"      -> "Onay Bekliyor"
    "completed"   -> "Tamamlandı"
    else          -> s
}

internal fun effectiveProgress(t: Task): Int {
    if (t.isNumerical && t.targetValue > 0.0) {
        return ((t.currentValue / t.targetValue) * 100).toInt().coerceIn(0, 100)
    }
    return t.progressPercent.coerceIn(0, 100)
}

private fun newTaskId(): String = ""

// ════════════════════════════════════════════════════════════════════════════
// TasksScreen — Ana ekran
// ════════════════════════════════════════════════════════════════════════════

/**
 * Görev ekranı — artık kendi repository'sini çağırır, App.kt'den görev listesi almaz.
 *
 * @param user           Giriş yapan kullanıcı
 * @param lang           Arayüz dili
 * @param workspaceUsers Görev atama dialogu için çalışan listesi
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TasksScreen(
    user: User,
    lang: String,
    workspaceUsers: List<User>,
    onLogActivity: (String, String, String) -> Unit
) {
    val repo        = rememberTasksRepository()
    val workspaceId = user.workspaceId

    // ── State ────────────────────────────────────────────────────────────────
    var categories          by remember { mutableStateOf<List<TaskCategory>>(emptyList()) }
    var selectedCategoryId  by remember { mutableStateOf("all") }
    var tasks               by remember { mutableStateOf<List<Task>>(emptyList()) }
    var allTasks            by remember { mutableStateOf<List<Task>>(emptyList()) }
    var activeTab           by remember { mutableIntStateOf(0) } // 0=Aktif, 1=Tamamlanan
    var showCategoryDropdown by remember { mutableStateOf(false) }

    var showAddCategory     by remember { mutableStateOf(false) }
    var showCreateTask      by remember { mutableStateOf(false) }
    var showExportDialog    by remember { mutableStateOf(false) }
    var exportGeneral       by remember { mutableStateOf(false) }
    var snackMessage        by remember { mutableStateOf<String?>(null) }
    val snackState          = remember { SnackbarHostState() }
    // Kategori yönetimi
    var categoryToDelete    by remember { mutableStateOf<TaskCategory?>(null) }
    var categoryToRename    by remember { mutableStateOf<TaskCategory?>(null) }
    var catContextMenuId    by remember { mutableStateOf<String?>(null) } // hangi kat için ⋮ menüsü açık

    val canAssign = user.role == "manager" || user.role == "engineer" || user.role == "foreman"
    val canExport = user.role == "manager" || user.role == "engineer"

    // ── Eksporter ─────────────────────────────────────────────────────────────
    val exporter = rememberTaskExporter { ok, msg ->
        snackMessage = if (ok) msg else "Hata: $msg"
    }

    // ── Snackbar ──────────────────────────────────────────────────────────────
    LaunchedEffect(snackMessage) {
        val m = snackMessage ?: return@LaunchedEffect
        snackState.showSnackbar(m)
        snackMessage = null
    }

    // ── Kategori dinleyicisi ──────────────────────────────────────────────────
    LaunchedEffect(workspaceId) {
        repo.observeCategories(workspaceId) { cats: List<TaskCategory> ->
            categories = cats
            
            // Otomatik Uyuşmazlık Düzeltme: ID'si ismiyle eşleşmeyen kategorileri arka planda otomatik olarak yeni ID'ye göç ettir
            cats.forEach { cat ->
                val expectedId = cat.name.trim().replace("/", "-")
                if (cat.id != expectedId && expectedId.isNotBlank()) {
                    repo.renameCategory(workspaceId, cat.id, cat.name) { _, _ -> }
                }
            }

            // İlk yüklemede seçili kategori yoksa ilkini otomatik seç
            if (selectedCategoryId == "all" && cats.isNotEmpty()) {
                selectedCategoryId = cats.first().id
            }
        }
    }

    // ── Seçili kategorinin görev dinleyicisi ──────────────────────────────────
    LaunchedEffect(workspaceId, selectedCategoryId) {
        if (selectedCategoryId.isNotBlank() && selectedCategoryId != "all") {
            repo.observeTasks(workspaceId, selectedCategoryId) { list: List<Task> -> tasks = list }
        } else {
            tasks = emptyList()
        }
    }

    // ── Tüm görevler (işçi ve genel liste için) ────────────────────────────────
    LaunchedEffect(workspaceId) {
        repo.observeAllTasks(workspaceId) { all: List<Task> -> allTasks = all }
    }

    // ── Dinamik Kategori Adı Eşleme (Kategori ismi değiştiğinde Excel ve UI'da güncellenmesi için) ──
    val resolvedTasks = remember(tasks, categories) {
        tasks.map { t ->
            val catName = categories.firstOrNull { it.id == t.categoryId }?.name ?: t.category
            if (t.category != catName) t.copy(category = catName) else t
        }
    }

    val resolvedAllTasks = remember(allTasks, categories) {
        allTasks.map { t ->
            val catName = categories.firstOrNull { it.id == t.categoryId }?.name ?: t.category
            if (t.category != catName) t.copy(category = catName) else t
        }
    }

    // ── Filtrelenmiş görevler ─────────────────────────────────────────────────
    val filteredTasks: List<Task> = remember(resolvedTasks, resolvedAllTasks, user.email, user.role, activeTab, selectedCategoryId) {
        val source = if (selectedCategoryId.isBlank() || selectedCategoryId == "all") {
            resolvedAllTasks
        } else {
            resolvedTasks
        }
        val base = if (canAssign) source
        else source.filter { it.assigneeEmail.equals(user.email, ignoreCase = true) }
        
        when (activeTab) {
            0    -> base.filter { it.status != "completed" }
            1    -> base.filter { it.status == "completed" }
            else -> base
        }
    }

    val displayCategories = remember(categories) {
        listOf(TaskCategory(id = "all", name = Localization.t("Tümü", lang))) + categories
    }

    val selectedCategory = remember(categories, selectedCategoryId) {
        categories.firstOrNull { it.id == selectedCategoryId }
    }

    // ── Dialoglar ─────────────────────────────────────────────────────────────
    if (showAddCategory) {
        AddCategoryDialog(
            lang      = lang,
            onAdd     = { name -> repo.addCategory(workspaceId, name) { _, _ -> } },
            onDismiss = { showAddCategory = false }
        )
    }

    if (showCreateTask) {
        CreateTaskDialog(
            workspaceUsers    = workspaceUsers,
            currentUser       = user,
            categories        = categories,
            selectedCategoryId = selectedCategoryId,
            lang              = lang,
            onDismiss         = { showCreateTask = false },
            onSave            = { task: Task, catId: String ->
                repo.saveTask(workspaceId, catId, task) { ok: Boolean, err: String? ->
                    snackMessage = if (ok) "Görev oluşturuldu." else "Hata: $err"
                }
                showCreateTask = false
            }
        )
    }

    if (showExportDialog) {
        TaskExportDialog(
            lang             = lang,
            categoryName     = selectedCategory?.name ?: "",
            general          = exportGeneral || selectedCategoryId == "all",
            onGeneralChange  = { exportGeneral = it },
            onOpen = {
                exporter.open(if (exportGeneral || selectedCategoryId == "all") resolvedAllTasks else resolvedTasks)
                showExportDialog = false
            },
            onDownload = {
                exporter.download(if (exportGeneral || selectedCategoryId == "all") resolvedAllTasks else resolvedTasks)
                showExportDialog = false
            },
            onDismiss = { showExportDialog = false }
        )
    }

    // ── Kategori Sil onay dialogu ──────────────────────────────────────────────
    categoryToDelete?.let { cat ->
        AlertDialog(
            onDismissRequest = { categoryToDelete = null },
            title   = { Text("Kategoriyi Sil") },
            text    = { Text("\"${cat.name}\" kategorisini silmek istediğinize emin misiniz?\nKategorideki görevler Firestore'da kalır.") },
            confirmButton = {
                TextButton(onClick = {
                    repo.deleteCategory(workspaceId, cat.id) { ok, err ->
                        snackMessage = if (ok) "\"${cat.name}\" silindi." else "Hata: $err"
                        if (ok && selectedCategoryId == cat.id) {
                            selectedCategoryId = categories.firstOrNull { it.id != cat.id }?.id ?: "all"
                        }
                    }
                    categoryToDelete = null
                }) { Text("Sil", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { categoryToDelete = null }) { Text("İptal") }
            }
        )
    }

    // ── Kategori Yeniden Adlandır dialogu ─────────────────────────────────────
    categoryToRename?.let { cat ->
        var newCatName by remember(cat.id) { mutableStateOf(cat.name) }
        AlertDialog(
            onDismissRequest = { categoryToRename = null },
            title   = { Text("Kategoriyi Adlandır") },
            text    = {
                OutlinedTextField(
                    value         = newCatName,
                    onValueChange = { newCatName = it },
                    label         = { Text("Yeni İsim") },
                    singleLine    = true,
                    modifier      = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = newCatName.isNotBlank() && newCatName != cat.name,
                    onClick = {
                        repo.renameCategory(workspaceId, cat.id, newCatName) { ok, err ->
                            snackMessage = if (ok) "\"${cat.name}\" → \"$newCatName\" olarak güncellendi." else "Hata: $err"
                            if (ok && selectedCategoryId == cat.id) {
                                selectedCategoryId = newCatName.trim().replace("/", "-")
                            }
                        }
                        categoryToRename = null
                    }
                ) { Text("Kaydet") }
            },
            dismissButton = {
                TextButton(onClick = { categoryToRename = null }) { Text("İptal") }
            }
        )
    }

    // ── Ana düzen ─────────────────────────────────────────────────────────────
    Scaffold(snackbarHost = { SnackbarHost(snackState) }) { _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
        ) {
            // ── Başlık satırı ─────────────────────────────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment     = Alignment.CenterVertically
            ) {
                Text(
                    text       = Localization.t("Görevlendirmeler", lang),
                    fontSize   = 23.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color      = MaterialTheme.colorScheme.primary
                )
                if (canExport) {
                    OutlinedButton(
                        onClick          = { showExportDialog = true },
                        shape            = RoundedCornerShape(8.dp),
                        contentPadding   = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier         = Modifier.height(34.dp),
                        border           = BorderStroke(1.dp, Color(0xFF2E7D32))
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color(0xFF2E7D32))
                        Spacer(Modifier.width(4.dp))
                        Text("Excel", fontSize = 11.sp, color = Color(0xFF2E7D32))
                    }
                }
            }

            // ── Kategori ve İşlem Satırı ──────────────────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment     = Alignment.CenterVertically
            ) {
                // Left group: Kategori Dropdown & Kategori Ekle
                Row(
                    modifier              = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment     = Alignment.CenterVertically
                ) {
                    val categoryButtonText = remember(selectedCategoryId, selectedCategory) {
                        when {
                            selectedCategory != null    -> selectedCategory.name
                            selectedCategoryId == "all" -> "Tümü"
                            else                        -> "Kategori"
                        }
                    }
                    
                    Box {
                        OutlinedButton(
                            onClick        = { showCategoryDropdown = true },
                            shape          = RoundedCornerShape(8.dp),
                            modifier       = Modifier.height(38.dp).widthIn(max = 160.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text     = categoryButtonText,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector        = Icons.Default.KeyboardArrowDown,
                                contentDescription = null,
                                modifier           = Modifier.size(18.dp)
                            )
                        }

                        DropdownMenu(
                            expanded         = showCategoryDropdown,
                            onDismissRequest = { showCategoryDropdown = false }
                        ) {
                            displayCategories.forEach { cat ->
                                val isSelected = cat.id == selectedCategoryId
                                val isReal     = cat.id != "all"
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            modifier              = Modifier.fillMaxWidth(),
                                            verticalAlignment     = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment     = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                if (isSelected) {
                                                    Icon(
                                                        imageVector        = Icons.Default.Check,
                                                        contentDescription = null,
                                                        modifier           = Modifier.size(16.dp),
                                                        tint               = MaterialTheme.colorScheme.primary
                                                    )
                                                } else {
                                                    Spacer(Modifier.width(16.dp))
                                                }
                                                Text(cat.name, fontSize = 14.sp, modifier = Modifier.weight(1f))
                                            }
                                            // Gerçek kategori → ⋮ menüsü
                                            if (isReal && canAssign) {
                                                Box {
                                                    IconButton(
                                                        onClick  = { catContextMenuId = cat.id },
                                                        modifier = Modifier.size(28.dp)
                                                    ) {
                                                        Icon(
                                                            Icons.Default.MoreVert,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    }
                                                    DropdownMenu(
                                                        expanded         = catContextMenuId == cat.id,
                                                        onDismissRequest = { catContextMenuId = null }
                                                    ) {
                                                        DropdownMenuItem(
                                                            text    = { Text("Yeniden Adlandır", fontSize = 13.sp) },
                                                            onClick = {
                                                                catContextMenuId     = null
                                                                showCategoryDropdown = false
                                                                categoryToRename     = cat
                                                            },
                                                            leadingIcon = {
                                                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                                            }
                                                        )
                                                        DropdownMenuItem(
                                                            text    = { Text("Sil", fontSize = 13.sp, color = MaterialTheme.colorScheme.error) },
                                                            onClick = {
                                                                catContextMenuId     = null
                                                                showCategoryDropdown = false
                                                                categoryToDelete     = cat
                                                            },
                                                            leadingIcon = {
                                                                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                                                            }
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    },
                                    onClick = {
                                        selectedCategoryId = cat.id
                                        showCategoryDropdown = false
                                    }
                                )
                            }
                        }
                    }

                    if (canAssign) {
                        OutlinedButton(
                            onClick        = { showCategoryDropdown = false; showAddCategory = true },
                            shape          = RoundedCornerShape(8.dp),
                            modifier       = Modifier.height(38.dp).width(130.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(Localization.t("Kategori Ekle", lang), fontSize = 13.sp, maxLines = 1)
                        }
                    }
                }

                // Right group: Görev Ver
                if (canAssign) {
                    Button(
                        onClick        = { showCategoryDropdown = false; showCreateTask = true },
                        shape          = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier       = Modifier.height(38.dp).width(110.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(Localization.t("Görev Ver", lang), fontSize = 13.sp, maxLines = 1)
                    }
                }
            }
            // ── Sekme: Aktif / Tamamlanan (Tam ekran genişliğinde) ─────────────
            TabRow(
                selectedTabIndex = activeTab,
                containerColor   = MaterialTheme.colorScheme.surfaceVariant,
                contentColor     = MaterialTheme.colorScheme.primary,
                modifier         = Modifier.fillMaxWidth()
            ) {
                Tab(
                    selected = activeTab == 0,
                    onClick  = { activeTab = 0 },
                    text = {
                        Text(
                            Localization.t("Aktif", lang),
                            fontWeight = if (activeTab == 0) FontWeight.Bold else FontWeight.Normal,
                            fontSize   = 14.sp
                        )
                    }
                )
                Tab(
                    selected = activeTab == 1,
                    onClick  = { activeTab = 1 },
                    text = {
                        Text(
                            Localization.t("Tamamlanan", lang),
                            fontWeight = if (activeTab == 1) FontWeight.Bold else FontWeight.Normal,
                            fontSize   = 14.sp
                        )
                    }
                )
            }

            // ── Görev listesi ─────────────────────────────────────────────────
            when {
                selectedCategoryId.isBlank() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text  = if (categories.isEmpty())
                                Localization.t("Henüz görev kategorisi yok. Yöneticinizden kategori oluşturmasını isteyin.", lang)
                            else
                                Localization.t("Bir kategori seçin.", lang),
                            color   = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(24.dp)
                        )
                    }
                }
                filteredTasks.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text     = Localization.t(if (activeTab == 0) "Aktif görev yok." else "Tamamlanan görev yok.", lang),
                            color    = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 14.sp
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        modifier          = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding    = PaddingValues(vertical = 10.dp)
                    ) {
                        items(filteredTasks, key = { it.id }) { task ->
                            TaskCard(
                                task        = task,
                                currentUser = user,
                                lang        = lang,
                                repo        = repo,
                                workspaceId = workspaceId,
                                categoryId  = task.categoryId,
                                canAssign   = canAssign,
                                onDelete    = { t ->
                                    repo.deleteTask(workspaceId, t.categoryId, t.id) { _, _ -> }
                                },
                                onSnack     = { snackMessage = it },
                                onLogActivity = onLogActivity
                            )
                        }
                    }
                }
            }
        }
    }
}

// ════════════════════════════════════════════════════════════════════════════
// TaskCard
// ════════════════════════════════════════════════════════════════════════════

@Composable
private fun TaskCard(
    task        : Task,
    currentUser : User,
    lang        : String,
    repo        : TasksRepository,
    workspaceId : String,
    categoryId  : String,
    canAssign   : Boolean,
    onDelete    : (Task) -> Unit,
    onSnack     : (String) -> Unit,
    onLogActivity: (String, String, String) -> Unit
) {
    val isCompleted = task.status == "completed"
    val isBlocked   = task.status == "blocked"
    val isReview    = task.status == "review"
    val isAssignee  = task.assigneeEmail.equals(currentUser.email, ignoreCase = true)
    val canEdit     = !canAssign && isAssignee && !isCompleted && !isBlocked && !isReview

    var showDashboard by remember { mutableStateOf(false) }
    var showSorun     by remember { mutableStateOf(false) }
    var showDelete    by remember { mutableStateOf(false) }

    // Inline düzenleme (işçi alanı) - Her seferinde girilen yeni miktar eski miktarın üstüne eklenir
    var editValue by remember(task.id) {
        mutableStateOf("")
    }
    var editNote  by remember(task.id) { mutableStateOf("") }
    var isSaving  by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape    = RoundedCornerShape(12.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isCompleted) 0.dp else 2.dp),
        border   = when {
            isCompleted            -> BorderStroke(1.5.dp, Color(0xFF4CAF50))
            task.status == "blocked" -> BorderStroke(1.5.dp, Color(0xFFD32F2F))
            else                   -> null
        },
        colors   = CardDefaults.cardColors(
            containerColor = when {
                isCompleted            -> Color(0xFFE8F5E9)
                task.status == "blocked" -> Color(0xFFFFF3E0)
                else                   -> MaterialTheme.colorScheme.surface
            }
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {

            // ── Başlık + Öncelik + Sil ─────────────────────────────────────
            Row(
                modifier          = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text       = task.title,
                    fontWeight = FontWeight.Bold,
                    fontSize   = 15.sp,
                    color      = when {
                        isCompleted            -> Color(0xFF2E7D32)
                        task.status == "blocked" -> Color(0xFFB71C1C)
                        else                   -> MaterialTheme.colorScheme.onSurface
                    },
                    modifier   = Modifier.weight(1f)
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment     = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .background(priorityColor(task.priority).copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text       = priorityLabel(task.priority),
                            fontSize   = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color      = priorityColor(task.priority)
                        )
                    }
                    if (canAssign) {
                        IconButton(
                            onClick  = { showDelete = true },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Sil",
                                tint               = MaterialTheme.colorScheme.error,
                                modifier           = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            // ── Başlangıç tarihi + Sorumlu ────────────────────────────────
            Row(
                modifier              = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment     = Alignment.CenterVertically
            ) {
                val dateDisplay = when {
                    task.startedAt.isNotBlank()  -> "📅 ${task.startedAt}"
                    task.deadline.isNotBlank()   -> "⏰ ${task.deadline}"
                    else                         -> ""
                }
                if (dateDisplay.isNotBlank()) {
                    Text(dateDisplay, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        modifier         = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text       = task.assigneeName.firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                            fontSize   = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color      = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(task.assigneeName, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                }
            }

            // ── Açıklama ──────────────────────────────────────────────────
            if (task.description.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text     = task.description,
                    fontSize = 12.sp,
                    color    = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(8.dp))

            // ── Sayısal ilerleme (işçi: düzenlenebilir | yönetici: sadece okunur) ──
            if (task.isNumerical && task.targetValue > 0.0 && !isCompleted) {
                if (canEdit) {
                    OutlinedTextField(
                        value         = editValue,
                        onValueChange = { editValue = it },
                        label         = { Text("Eklenecek Miktar (${task.unit})", fontSize = 11.sp) },
                        placeholder   = { Text("Mevcut: ${donutFmtCard(task.currentValue)} / Hedef: ${donutFmtCard(task.targetValue)} ${task.unit}") },
                        singleLine    = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier      = Modifier.fillMaxWidth(),
                        textStyle     = androidx.compose.ui.text.TextStyle(fontSize = 14.sp)
                    )
                    Spacer(Modifier.height(4.dp))
                    OutlinedTextField(
                        value         = editNote,
                        onValueChange = { editNote = it },
                        label         = { Text("Not / Açıklama", fontSize = 11.sp) },
                        singleLine    = true,
                        modifier      = Modifier.fillMaxWidth(),
                        textStyle     = androidx.compose.ui.text.TextStyle(fontSize = 14.sp)
                    )
                    Spacer(Modifier.height(6.dp))
                    Button(
                        onClick = {
                            val addedVal = editValue.replace(',', '.').toDoubleOrNull() ?: 0.0
                            val newVal = task.currentValue + addedVal
                            val (y, m, d) = currentDate()
                            val today = "$d.$m.$y"
                            val newStatus = when {
                                newVal >= task.targetValue -> "review"
                                newVal > 0.0              -> "in_progress"
                                else                      -> task.status
                            }
                            val updated = task.copy(
                                currentValue = newVal,
                                status       = newStatus,
                                note         = editNote,
                                startedAt    = if (task.startedAt.isBlank() && newVal > 0.0) today else task.startedAt
                            )
                            isSaving = true
                            repo.saveTask(workspaceId, categoryId, updated) { ok, err ->
                                isSaving = false
                                if (!ok) onSnack("Hata: $err")
                                else {
                                    editValue = "" // Sıfırla
                                    editNote = ""  // Sıfırla
                                }
                            }
                        },
                        enabled        = !isSaving,
                        modifier       = Modifier.fillMaxWidth(),
                        shape          = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        if (isSaving) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                        else Text(Localization.t("İlerlemeyi Kaydet", lang), fontSize = 13.sp)
                    }
                } else {
                    // Yönetici/diğer → sadece okunur ilerleme çubuğu
                    Row(
                        modifier              = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text  = "📊 ${donutFmtCard(task.currentValue)} / ${donutFmtCard(task.targetValue)} ${task.unit}",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text       = "%${effectiveProgress(task)}",
                            fontSize   = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color      = if (isCompleted) Color(0xFF4CAF50) else MaterialTheme.colorScheme.primary
                        )
                    }
                    LinearProgressIndicator(
                        progress       = effectiveProgress(task) / 100f,
                        modifier       = Modifier.fillMaxWidth().padding(top = 4.dp).clip(RoundedCornerShape(3.dp)),
                        color          = if (isCompleted) Color(0xFF4CAF50) else MaterialTheme.colorScheme.primary,
                        trackColor     = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
            } else if (canEdit) {
                // Sayısal olmayan görevde işçi not girebilir
                OutlinedTextField(
                    value         = editNote,
                    onValueChange = { editNote = it },
                    label         = { Text("Not / Açıklama", fontSize = 11.sp) },
                    singleLine    = true,
                    modifier      = Modifier.fillMaxWidth(),
                    textStyle     = androidx.compose.ui.text.TextStyle(fontSize = 14.sp)
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier              = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val updated = task.copy(note = editNote, status = "in_progress")
                            repo.saveTask(workspaceId, categoryId, updated) { ok, _ ->
                                if (ok) editNote = ""
                            }
                        },
                        modifier       = Modifier.weight(1f),
                        shape          = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        Text(Localization.t("Kaydet", lang), fontSize = 13.sp)
                    }
                    Button(
                        onClick = {
                            val updated = task.copy(note = editNote, status = "review")
                            repo.saveTask(workspaceId, categoryId, updated) { ok, _ ->
                                if (ok) editNote = ""
                            }
                        },
                        modifier       = Modifier.weight(1f),
                        shape          = RoundedCornerShape(8.dp),
                        colors         = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        Text(Localization.t("Tamamla", lang), fontSize = 13.sp)
                    }
                }
            } else if (task.note.isNotBlank()) {
                Text("💬 ${task.note}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            val isCreator = currentUser.email.equals(task.creatorEmail, ignoreCase = true)
            val canApprove = isCreator || currentUser.role == "boss" || currentUser.role == "manager" || currentUser.role == "engineer"
            if (task.status == "review" && canApprove) {
                Spacer(Modifier.height(10.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors   = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                     )
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text       = Localization.t("Görev inceleme bekliyor. Onayla veya revize iste.", lang),
                            fontSize   = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color      = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier              = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    val (y, m, d) = currentDate()
                                    val today = "$d.$m.$y"
                                    val updated = task.copy(status = "completed", completedAt = today)
                                    repo.saveTask(workspaceId, categoryId, updated) { ok, _ ->
                                        if (ok) {
                                            onLogActivity("task_completed", "${currentUser.name} '${task.title}' görevini onayladı (Tamamlandı)", currentUser.email)
                                        }
                                    }
                                },
                                modifier       = Modifier.weight(1f),
                                colors         = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32)),
                                shape          = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(vertical = 4.dp)
                            ) {
                                Text(Localization.t("Onayla", lang), fontSize = 12.sp, color = Color.White)
                            }
                            OutlinedButton(
                                onClick = {
                                     val updated = task.copy(status = "in_progress")
                                     repo.saveTask(workspaceId, categoryId, updated) { _, _ -> }
                                },
                                modifier       = Modifier.weight(1f),
                                colors         = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFC62828)),
                                border         = BorderStroke(1.dp, Color(0xFFC62828)),
                                shape          = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(vertical = 4.dp)
                            ) {
                                Text(Localization.t("Revize İste", lang), fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            val canResolve = isCreator || currentUser.role == "manager" || currentUser.role == "boss" || currentUser.role == "engineer"
            if (task.status == "blocked" && canResolve) {
                Spacer(Modifier.height(10.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors   = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                    )
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text       = "⚠️ Görevde sorun bildirildi. Sorun çözüldü mü?",
                            fontSize   = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color      = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = {
                                val (y, m, d) = currentDate()
                                val today = "$d.$m.$y"
                                val updated = task.copy(
                                    status           = if (task.currentValue > 0.0) "in_progress" else "pending",
                                    blockedReason    = "",
                                    evidencePhotoUrl = "",
                                    resolvedByName   = currentUser.name,
                                    resolvedByEmail  = currentUser.email,
                                    resolvedAt       = today
                                )
                                repo.saveTask(workspaceId, categoryId, updated) { ok, err ->
                                    if (!ok) onSnack("Hata: $err")
                                    else {
                                        onLogActivity("task_resolved", "${currentUser.name} '${task.title}' görevindeki sorunu çözdü", currentUser.email)
                                        repo.deleteEvidencePhoto(workspaceId, categoryId, task.id, "sorunlar") { success, deleteErr ->
                                            if (!success && deleteErr != null) {
                                                onSnack("Fotoğraf silinemedi: $deleteErr")
                                            }
                                        }
                                    }
                                }
                            },
                            modifier       = Modifier.fillMaxWidth(),
                            colors         = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32)),
                            shape          = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(vertical = 4.dp)
                        ) {
                            Text("Sorun Çözüldü", fontSize = 12.sp, color = Color.White)
                        }
                    }
                }
            }

            // ── Sorun açıklaması (kart üstünde özet) ─────────────────────
            if (task.blockedReason.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text     = "⚠️ ${task.blockedReason}",
                    fontSize = 12.sp,
                    color    = Color(0xFFB71C1C),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(10.dp))

            // ── İki buton: Dashboard + Sorun ──────────────────────────────
            Row(
                modifier              = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick        = { showDashboard = true },
                    modifier       = Modifier.weight(1f),
                    shape          = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(vertical = 6.dp)
                ) {
                    Text("📊 Dashboard", fontSize = 12.sp)
                }
                Button(
                    onClick  = { showSorun = true },
                    modifier = Modifier.weight(1f),
                    shape    = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(vertical = 6.dp),
                    colors   = ButtonDefaults.buttonColors(
                        containerColor = when {
                            task.status == "blocked" || task.blockedReason.isNotBlank() -> Color(0xFFD32F2F)
                            else -> Color(0xFFF57C00)
                        }
                    )
                ) {
                    Text(
                        text  = if (task.status == "blocked" || task.blockedReason.isNotBlank()) "⚠️ Sorun Var" else "⚠️ Sorun",
                        fontSize = 12.sp,
                        color = Color.White
                    )
                }
            }
        }
    }

    // ── Dialoglar ──────────────────────────────────────────────────────────
    if (showDashboard) {
        TaskDashboardDialog(task = task, lang = lang, onDismiss = { showDashboard = false })
    }

    if (showSorun) {
        TaskSorunDialog(
            task        = task,
            isAssigner  = canAssign || !isAssignee,
            repo        = repo,
            workspaceId = workspaceId,
            categoryId  = categoryId,
            lang        = lang,
            currentUser = currentUser,
            onSnack     = onSnack,
            onDismiss   = { showSorun = false },
            onLogActivity = onLogActivity
        )
    }

    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title            = { Text("Görevi Sil", fontWeight = FontWeight.Bold) },
            text             = { Text("\"${task.title}\" görevi kalıcı olarak silinecek. Emin misiniz?") },
            confirmButton    = {
                TextButton(onClick = { onDelete(task); showDelete = false }) {
                    Text("Evet, Sil", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDelete = false }) { Text("İptal") }
            }
        )
    }
}

// ════════════════════════════════════════════════════════════════════════════
// TaskDashboardDialog
// ════════════════════════════════════════════════════════════════════════════

@Composable
private fun TaskDashboardDialog(task: Task, lang: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title            = {
            Text(
                "📊 ${task.title}",
                fontWeight = FontWeight.Bold,
                fontSize   = 16.sp,
                maxLines   = 2
            )
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier            = Modifier.fillMaxWidth()
            ) {
                if (task.isNumerical && task.targetValue > 0.0) {
                    DonutProgressChart(
                        current  = task.currentValue,
                        target   = task.targetValue,
                        unit     = task.unit,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                        size     = 180.dp
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text       = "${donutFmtCard(task.currentValue)} / ${donutFmtCard(task.targetValue)} ${task.unit}",
                        fontSize   = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                } else {
                    // Sayısal olmayan: durum + ilerleme özeti
                    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        InfoRow("Durum", statusLabel(task.status))
                        InfoRow("Atanan", task.assigneeName)
                        if (task.deadline.isNotBlank()) InfoRow("Son Teslim", task.deadline)
                        if (task.startedAt.isNotBlank()) InfoRow("Başlangıç", task.startedAt)
                        if (task.completedAt.isNotBlank()) InfoRow("Bitiş", task.completedAt)
                        if (task.note.isNotBlank()) InfoRow("Not", task.note)
                        if (task.blockedReason.isNotBlank()) InfoRow("Sorun", task.blockedReason)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(Localization.t("Kapat", lang)) }
        }
    )
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier              = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp))
    }
}

// ════════════════════════════════════════════════════════════════════════════
// TaskSorunDialog
// ════════════════════════════════════════════════════════════════════════════

@Composable
private fun TaskSorunDialog(
    task        : Task,
    isAssigner  : Boolean,
    repo        : TasksRepository,
    workspaceId : String,
    categoryId  : String,
    lang        : String,
    currentUser : User,
    onSnack     : (String) -> Unit,
    onDismiss   : () -> Unit,
    onLogActivity: (String, String, String) -> Unit
) {
    var blockedReason by remember { mutableStateOf(task.blockedReason) }
    var photoUrl      by remember { mutableStateOf(task.evidencePhotoUrl) }
    var isUploading   by remember { mutableStateOf(false) }
    var zoomUrl       by remember { mutableStateOf<String?>(null) }

    // Kamera / galeri tarayıcısı (fiş tarafındaki hazır altyapı)
    val scanner = rememberReceiptScanner { result ->
        if (result?.imagePath != null) {
            isUploading = true
            repo.uploadEvidencePhoto(workspaceId, categoryId, task.id, result.imagePath!!, "sorunlar") { url, err ->
                isUploading = false
                if (url != null) {
                    photoUrl = url
                    val updated = task.copy(
                        evidencePhotoUrl = url,
                        blockedReason    = blockedReason,
                        status           = "blocked",
                        resolvedByName   = "",
                        resolvedByEmail  = "",
                        resolvedAt       = ""
                    )
                    repo.saveTask(workspaceId, categoryId, updated) { _, _ -> }
                    onSnack("Fotoğraf yüklendi.")
                } else {
                    onSnack("Fotoğraf yüklenemedi: $err")
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title            = {
            Text(
                "⚠️ ${if (isAssigner) "Sorun Raporu" else "Sorun Bildir"}",
                fontWeight = FontWeight.Bold,
                fontSize   = 16.sp
            )
        },
        text = {
            Column(
                modifier            = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isAssigner) {
                    // Yönetici görünümü: sadece okuma
                    if (task.blockedReason.isNotBlank()) {
                        Text("Bildirilen Sorun:", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
                        Text(task.blockedReason, fontSize = 14.sp)
                    } else {
                        Text(Localization.t("Henüz sorun bildirilmemiş.", lang), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (task.evidencePhotoUrl.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text("Kanıt Fotoğrafı (Büyütmek için dokunun):", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Spacer(Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { zoomUrl = task.evidencePhotoUrl }
                        ) {
                            TaskNetworkImage(
                                url = task.evidencePhotoUrl,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                } else {
                    // İşçi görünümü: sorun girişi + fotoğraf
                    OutlinedTextField(
                        value         = blockedReason,
                        onValueChange = { blockedReason = it },
                        label         = { Text(Localization.t("Sorun Açıklaması", lang)) },
                        modifier      = Modifier.fillMaxWidth(),
                        minLines      = 2
                    )
                    if (isUploading) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment     = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            Text(Localization.t("Fotoğraf yükleniyor...", lang), fontSize = 12.sp)
                        }
                    } else {
                        OutlinedButton(
                            onClick = { scanner() },
                            modifier = Modifier.fillMaxWidth(),
                            shape   = RoundedCornerShape(8.dp)
                        ) {
                            Text("📷 ${Localization.t("Fotoğraf Çek / Galeriden Seç", lang)}", fontSize = 13.sp)
                        }
                    }
                    if (photoUrl.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text("Yüklenen Fotoğraf (Büyütmek için dokunun):", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Spacer(Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { zoomUrl = photoUrl }
                        ) {
                            TaskNetworkImage(
                                url = photoUrl,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (!isAssigner) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onDismiss) { Text(Localization.t("İptal", lang)) }
                    Button(
                        onClick = {
                            if (blockedReason.isNotBlank()) {
                                val updated = task.copy(
                                    blockedReason    = blockedReason,
                                    evidencePhotoUrl = photoUrl,
                                    status           = "blocked",
                                    resolvedByName   = "",
                                    resolvedByEmail  = "",
                                    resolvedAt       = ""
                                )
                                repo.saveTask(workspaceId, categoryId, updated) { ok, err ->
                                    if (!ok) onSnack("Kayıt başarısız: $err")
                                    else {
                                        onLogActivity("task_blocked", "${currentUser.name} '${task.title}' görevinde sorun bildirdi: $blockedReason", currentUser.email)
                                    }
                                }
                                onDismiss()
                            }
                        },
                        enabled = blockedReason.isNotBlank()
                    ) { Text(Localization.t("Kaydet", lang)) }
                }
            } else {
                TextButton(onClick = onDismiss) { Text(Localization.t("Kapat", lang)) }
            }
        }
    )

    // Zoom Dialog
    zoomUrl?.let { url ->
        ZoomableImageDialog(url = url, onDismiss = { zoomUrl = null })
    }
}

// ════════════════════════════════════════════════════════════════════════════
// AddCategoryDialog
// ════════════════════════════════════════════════════════════════════════════

@Composable
private fun AddCategoryDialog(lang: String, onAdd: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title            = { Text(Localization.t("Kategori Ekle", lang), fontWeight = FontWeight.Bold) },
        text             = {
            OutlinedTextField(
                value         = name,
                onValueChange = { name = it },
                label         = { Text(Localization.t("Kategori Adı", lang)) },
                singleLine    = true,
                modifier      = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick  = { if (name.isNotBlank()) { onAdd(name.trim()); onDismiss() } },
                enabled  = name.isNotBlank()
            ) { Text(Localization.t("Ekle", lang)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(Localization.t("İptal", lang)) }
        }
    )
}

// ════════════════════════════════════════════════════════════════════════════
// TaskExportDialog
// ════════════════════════════════════════════════════════════════════════════

@Composable
internal fun TaskExportDialog(
    lang            : String,
    categoryName    : String,
    general         : Boolean,
    onGeneralChange : (Boolean) -> Unit,
    onOpen          : () -> Unit,
    onDownload      : () -> Unit,
    onDismiss       : () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                Localization.t("Dışa Aktar", lang),
                fontSize   = 18.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    Localization.t("Hangi kapsamda dışa aktarmak istersiniz?", lang),
                    fontSize = 13.sp,
                    color    = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier          = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable { onGeneralChange(!general) }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Switch(checked = general, onCheckedChange = onGeneralChange)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text       = if (general)
                            Localization.t("Genel (tüm kategoriler)", lang)
                        else
                            "${Localization.t("Sadece", lang)}: $categoryName",
                        fontSize   = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color      = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        },
        confirmButton = {
            Column(
                modifier              = Modifier.fillMaxWidth(),
                verticalArrangement   = Arrangement.spacedBy(6.dp)
            ) {
                Button(
                    onClick        = onOpen,
                    modifier       = Modifier.fillMaxWidth(),
                    shape          = RoundedCornerShape(8.dp),
                    colors         = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E88E5))
                ) {
                    Text(Localization.t("Aç (Excel)", lang), fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick        = onDownload,
                    modifier       = Modifier.fillMaxWidth(),
                    shape          = RoundedCornerShape(8.dp),
                    colors         = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
                ) {
                    Text(Localization.t("İndir (Excel)", lang), fontWeight = FontWeight.Bold)
                }
                TextButton(
                    onClick  = onDismiss,
                    modifier = Modifier.align(Alignment.End)
                ) { Text(Localization.t("Vazgeç", lang), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    )
}

// ════════════════════════════════════════════════════════════════════════════
// CreateTaskDialog
// ════════════════════════════════════════════════════════════════════════════

@Composable
private fun CreateTaskDialog(
    workspaceUsers     : List<User>,
    currentUser        : User,
    categories         : List<TaskCategory>,
    selectedCategoryId : String,
    lang               : String,
    onDismiss          : () -> Unit,
    onSave             : (Task, String) -> Unit
) {
    var title       by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var catId       by remember { mutableStateOf(selectedCategoryId) }
    var assignee    by remember { mutableStateOf<User?>(null) }
    var priority    by remember { mutableStateOf("medium") }
    var deadline    by remember { mutableStateOf("") }
    var isNumerical by remember { mutableStateOf(false) }
    var targetStr   by remember { mutableStateOf("") }
    var unit        by remember { mutableStateOf("") }
    var assigneeSearch by remember { mutableStateOf("") }

    val assignableUsers = remember(workspaceUsers, currentUser) {
        workspaceUsers.filter {
            it.role != "boss" &&
                    it.workspaceStatus == "approved" &&
                    !it.email.equals(currentUser.email, ignoreCase = true)
        }
    }
    val filteredUsers = remember(assignableUsers, assigneeSearch) {
        if (assigneeSearch.isBlank()) assignableUsers
        else assignableUsers.filter {
            "${it.name} ${it.surname}".contains(assigneeSearch, ignoreCase = true) ||
                    it.email.contains(assigneeSearch, ignoreCase = true)
        }
    }

    val priorities = listOf("low" to "Düşük", "medium" to "Orta", "high" to "Yüksek", "urgent" to "Acil")

    AlertDialog(
        onDismissRequest = onDismiss,
        title            = { Text(Localization.t("Yeni Görev", lang), fontWeight = FontWeight.Bold, fontSize = 17.sp) },
        text             = {
            Column(
                modifier            = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Kategori seçimi
                Text(Localization.t("Kategori", lang), fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(categories, key = { it.id }) { cat ->
                        FilterChip(
                            selected = catId == cat.id,
                            onClick  = { catId = cat.id },
                            label    = { Text(cat.name, fontSize = 12.sp) },
                            shape    = RoundedCornerShape(50)
                        )
                    }
                }

                // Başlık
                OutlinedTextField(
                    value         = title,
                    onValueChange = { title = it },
                    label         = { Text(Localization.t("Görev Başlığı", lang)) },
                    singleLine    = true,
                    modifier      = Modifier.fillMaxWidth()
                )

                // Açıklama
                OutlinedTextField(
                    value         = description,
                    onValueChange = { description = it },
                    label         = { Text(Localization.t("Açıklama / Talimatlar", lang)) },
                    minLines      = 2,
                    modifier      = Modifier.fillMaxWidth()
                )

                // Öncelik
                Text(Localization.t("Öncelik", lang), fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    priorities.forEach { (key, label) ->
                        FilterChip(
                            selected = priority == key,
                            onClick  = { priority = key },
                            label    = { Text(label, fontSize = 11.sp) },
                            shape    = RoundedCornerShape(50),
                            colors   = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = priorityColor(key).copy(alpha = 0.2f),
                                selectedLabelColor     = priorityColor(key)
                            )
                        )
                    }
                }

                // Son teslim tarihi
                OutlinedTextField(
                    value         = deadline,
                    onValueChange = { deadline = it },
                    label         = { Text(Localization.t("Son Teslim Tarihi (gg.aa.yy)", lang)) },
                    singleLine    = true,
                    modifier      = Modifier.fillMaxWidth()
                )

                // Sayısal hedef
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier          = Modifier.fillMaxWidth()
                ) {
                    Checkbox(checked = isNumerical, onCheckedChange = { isNumerical = it })
                    Text(Localization.t("Sayısal hedef (ör. metre, m², adet)", lang), fontSize = 13.sp)
                }
                if (isNumerical) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value         = targetStr,
                            onValueChange = { targetStr = it },
                            label         = { Text(Localization.t("Hedef Miktar", lang)) },
                            singleLine    = true,
                            modifier      = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        )
                        OutlinedTextField(
                            value         = unit,
                            onValueChange = { unit = it },
                            label         = { Text(Localization.t("Birim", lang)) },
                            singleLine    = true,
                            modifier      = Modifier.weight(1f)
                        )
                    }
                }

                // Çalışan seçimi
                Text(Localization.t("Görevi Ver", lang), fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                OutlinedTextField(
                    value         = assigneeSearch,
                    onValueChange = { assigneeSearch = it },
                    label         = { Text(Localization.t("Çalışan Ara...", lang)) },
                    singleLine    = true,
                    modifier      = Modifier.fillMaxWidth()
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 200.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    filteredUsers.forEach { u ->
                        val isSelected = assignee?.email == u.email
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.1f) else Color.Transparent)
                                .clickable { assignee = if (isSelected) null else u }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    "${u.name} ${u.surname}",
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    fontSize   = 13.sp
                                )
                                Text(u.email, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (isSelected) {
                                Text("✓", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onDismiss) { Text(Localization.t("İptal", lang)) }
                Button(
                    onClick  = {
                        val a = assignee ?: return@Button
                        if (title.isBlank() || catId.isBlank()) return@Button
                        val task = Task(
                            id            = newTaskId(),
                            title         = title.trim(),
                            categoryId    = catId,
                            category      = categories.firstOrNull { it.id == catId }?.name ?: "",
                            description   = description.trim(),
                            assigneeEmail = a.email,
                            assigneeName  = "${a.name} ${a.surname}".trim(),
                            priority      = priority,
                            status        = "pending",
                            deadline      = deadline.trim(),
                            isNumerical   = isNumerical,
                            targetValue   = targetStr.replace(',', '.').toDoubleOrNull() ?: 0.0,
                            unit          = unit.trim(),
                            creatorEmail  = currentUser.email,
                            creatorName   = "${currentUser.name} ${currentUser.surname}".trim()
                        )
                        onSave(task, catId)
                    },
                    enabled = title.isNotBlank() && catId.isNotBlank() && assignee != null
                ) { Text(Localization.t("Kaydet", lang)) }
            }
        }
    )
}

// ── Yardımcılar ─────────────────────────────────────────────────────────────

private fun donutFmtCard(v: Double): String =
    if (v == kotlin.math.floor(v)) v.toInt().toString()
    else {
        val i = v.toInt(); val d = ((v - i) * 10).toInt(); "$i.$d"
    }

@Composable
expect fun TaskNetworkImage(url: String, modifier: Modifier = Modifier)

@Composable
fun ZoomableImageDialog(
    url: String,
    onDismiss: () -> Unit
) {
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var rotation by remember { mutableStateOf(0f) }

    val state = rememberTransformableState { zoomChange, offsetChange, _ ->
        scale = (scale * zoomChange).coerceIn(1f, 5f)
        offset += offsetChange
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.9f))
        ) {
            // Görsel kapsayıcı
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (scale > 1f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    scale = 3f
                                }
                            }
                        )
                    }
                    .transformable(state = state)
            ) {
                TaskNetworkImage(
                    url = url,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .graphicsLayer(
                            scaleX       = scale,
                            scaleY       = scale,
                            translationX = offset.x,
                            translationY = offset.y,
                            rotationZ    = rotation
                        )
                )
            }

            // Kontrol Butonları (Döndür, Kapat)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .align(Alignment.TopEnd),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment     = Alignment.CenterVertically
            ) {
                // Döndür Butonu
                IconButton(
                    onClick  = { rotation = (rotation + 90f) % 360f },
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                ) {
                    Icon(
                        imageVector        = Icons.Default.Refresh,
                        contentDescription = "Döndür",
                        tint               = Color.White
                    )
                }

                // Kapat Butonu
                IconButton(
                    onClick  = onDismiss,
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                ) {
                    Icon(
                        imageVector        = Icons.Default.Close,
                        contentDescription = "Kapat",
                        tint               = Color.White
                    )
                }
            }
        }
    }
}
