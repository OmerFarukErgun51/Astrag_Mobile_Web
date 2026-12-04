package com.astrag.mobile.web.presentation.tasks

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.material.icons.filled.Person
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
import com.astrag.mobile.web.data.rememberLocalStore
import com.astrag.mobile.web.domain.model.Task
import com.astrag.mobile.web.presentation.dashboard.components.nowMillis
import com.astrag.mobile.web.domain.model.TaskAssignee
import com.astrag.mobile.web.domain.model.TaskCategory
import com.astrag.mobile.web.domain.model.Project
import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.domain.model.ProgressUpdate
import com.astrag.mobile.web.domain.roleLevel
import com.astrag.mobile.web.domain.roleDisplayName
import com.astrag.mobile.web.domain.workspaceJoinCutoff
import com.astrag.mobile.web.presentation.dashboard.components.currentDate
import com.astrag.mobile.web.presentation.dashboard.components.formatTimestamp
import com.astrag.mobile.web.presentation.dashboard.components.nowMillis
import com.astrag.mobile.web.presentation.navigation.Localization
import com.astrag.mobile.web.domain.isEntityNameTaken
import com.astrag.mobile.web.domain.canApproveTask
import com.astrag.mobile.web.domain.messageDraftAfterSend
import com.astrag.mobile.web.presentation.receipts.rememberReceiptScanner
import com.astrag.mobile.web.presentation.receipts.rememberCameraLauncher
import com.astrag.mobile.web.presentation.receipts.ReceiptDatePickerDialog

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

internal fun priorityLabel(p: String, lang: String): String = when (p) {
    "low"    -> Localization.t("Düşük", lang)
    "medium" -> Localization.t("Orta", lang)
    "high"   -> Localization.t("Yüksek", lang)
    "urgent" -> Localization.t("Acil", lang)
    else     -> p
}

internal fun statusLabel(s: String, lang: String): String = when (s) {
    "pending"     -> Localization.t("Beklemede", lang)
    "in_progress" -> Localization.t("Devam Ediyor", lang)
    "blocked"     -> Localization.t("Sorun Bildirildi", lang)
    "review"      -> Localization.t("Onay Bekliyor", lang)
    "completed"   -> Localization.t("Tamamlandı", lang)
    "revision"    -> Localization.t("Revize İstendi", lang)
    else          -> s
}

internal fun effectiveProgress(t: Task): Int {
    if (t.isNumerical && t.targetValue > 0.0) {
        return ((t.currentValue / t.targetValue) * 100).toInt().coerceIn(0, 100)
    }
    return t.progressPercent.coerceIn(0, 100)
}

private fun newTaskId(): String = "${nowMillis()}_${(100000..999999).random()}"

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
    workspaceName: String,  // Firebase Storage klasörü için görünür isim
    onLogActivity: (String, String, String) -> Unit,
    // Aşağı çekip yenilemede (App.kt'nin refreshTrigger'ı) bu ekranın kendi Firestore
    // dinleyicilerinin de (kategori/görev) koparılıp yeniden kurulması için.
    refreshKey: Int = 0,
    // Bildirim panelinden "bu görev cardına git" tıklamasıyla gelen hedef görev ID'si —
    // ilgili proje/kategori/sekmeye otomatik geçilir ve karta kaydırılır.
    targetTaskId: String? = null,
    // Yalnız gerçek bir sorun bildirimine tıklanınca true — o zaman karta gidince Sorun diyaloğu
    // da otomatik açılır. Diğer görev bildirimlerinde (yeni görev/onay bekliyor/vs.) yalnız karta
    // gidilir, hiçbir diyalog açılmaz.
    targetTaskAutoOpenSorun: Boolean = false,
    targetTaskAutoOpenMessages: Boolean = false,
    targetTaskProjectId: String? = null,
    targetTaskCategoryId: String? = null,
    targetTaskEventId: String? = null,
    onTargetTaskConsumed: () -> Unit = {},
    // Şantiyenin TÜM görevleri — App zaten dinliyor; verilirse ekran ikinci bir tam dinleyici
    // ağacı kurmaz (her yenilemede çoğalan dinleyiciler ve gereksiz okumalar önlenir).
    workspaceTasks: List<Task>? = null
) {
    val repo        = rememberTasksRepository()
    val workspaceId = user.workspaceId

    // ── State ────────────────────────────────────────────────────────────────
    // categories, her zaman SEÇİLİ PROJENİN Kategoriler alt-koleksiyonundan gelir (gerçek
    // Firestore nesting — bkz. TasksRepository.observeCategories(workspaceId, projectId, ...)).
    var categories          by remember { mutableStateOf<List<TaskCategory>>(emptyList()) }
    var projectDocs         by remember { mutableStateOf<List<Project>>(emptyList()) }
    // Seçili PROJE — gerçek Firestore doküman ID'si (GörevKategorileri/{id}).
    var selectedProjectId   by remember { mutableStateOf("") }
    var selectedCategoryId  by remember { mutableStateOf("all") }
    var tasks               by remember { mutableStateOf<List<Task>>(emptyList()) }
    var allTasks            by remember(workspaceId) { mutableStateOf<List<Task>>(emptyList()) }
    var activeTab           by remember { mutableIntStateOf(0) } // 0=Aktif, 1=Tamamlanan
    var showCategoryDropdown by remember { mutableStateOf(false) }
    var showProjectDropdown  by remember { mutableStateOf(false) }

    var showAddProject      by remember { mutableStateOf(false) }
    var showAddCategory     by remember { mutableStateOf(false) }
    var showCreateTask      by remember { mutableStateOf(false) }
    var showNoCategoryWarning by remember { mutableStateOf(false) }
    var showExportDialog    by remember { mutableStateOf(false) }
    var exportGeneral       by remember { mutableStateOf(false) }
    var snackMessage        by remember { mutableStateOf<String?>(null) }
    val snackState          = remember { SnackbarHostState() }
    // Kategori yönetimi
    var categoryToDelete    by remember { mutableStateOf<TaskCategory?>(null) }
    var categoryToRename    by remember { mutableStateOf<TaskCategory?>(null) }
    var catContextMenuId    by remember { mutableStateOf<String?>(null) } // hangi kat için ⋮ menüsü açık
    // Proje yönetimi
    var projectToDelete     by remember { mutableStateOf<Project?>(null) }
    var projectToRename     by remember { mutableStateOf<Project?>(null) }
    var projContextMenuId   by remember { mutableStateOf<String?>(null) } // hangi proje için ⋮ menüsü açık
    // Yeni eklenen proje, kimliği rastgele olduğu için adıyla bulunup seçilir (adlar tekildir).
    var pendingSelectProjectName by remember { mutableStateOf<String?>(null) }

    val canAssign = user.role == "manager" || user.role == "engineer" || user.role == "foreman"
    // Proje/kategori OLUŞTURMA-DÜZENLEME-SİLME yetkisi canAssign'dan (görev verme yetkisi) AYRI:
    // Formen görev verebilir ama proje/kategori ekleyemez/silemez/adlandıramaz — yalnız üst
    // rütbelilerin oluşturduğu projeler/kategoriler arasında gezinir (bkz. kullanıcı isteği).
    val canManageProjects = user.role == "manager" || user.role == "engineer"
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

    DisposableEffect(workspaceId, refreshKey) {
        val dispose = repo.observeProjects(workspaceId) { projs -> projectDocs = projs }
        onDispose { dispose() }
    }

    // Seçili proje artık listede yoksa (silindi/hiç seçilmediyse) ilk projeyi otomatik seç.
    LaunchedEffect(projectDocs) {
        val pending = pendingSelectProjectName
        if (pending != null) {
            val created = projectDocs.firstOrNull { isEntityNameTaken(pending, listOf(it.id to it.name)) }
            if (created != null) {
                selectedProjectId = created.id
                pendingSelectProjectName = null
                return@LaunchedEffect
            }
        }
        if (selectedProjectId.isBlank() || projectDocs.none { it.id == selectedProjectId }) {
            selectedProjectId = projectDocs.firstOrNull()?.id ?: ""
        }
    }

    val selectedProjectObj = remember(projectDocs, selectedProjectId) {
        projectDocs.firstOrNull { it.id == selectedProjectId }
    }
    val selectedProject = selectedProjectObj?.name ?: ""

    // ── Seçili projenin kategori dinleyicisi ──────────────────────────────────
    DisposableEffect(workspaceId, selectedProjectId, refreshKey) {
        if (selectedProjectId.isNotBlank()) {
            val dispose = repo.observeCategories(workspaceId, selectedProjectId) { cats: List<TaskCategory> ->
                categories = cats
            }
            onDispose { dispose() }
        } else {
            categories = emptyList()
            onDispose { }
        }
    }

    // Proje seçimi değişince, o projeye ait OLMAYAN seçili kategoriyi "Tümü"ne sıfırla.
    LaunchedEffect(selectedProjectId, categories) {
        if (selectedCategoryId != "all" && categories.none { it.id == selectedCategoryId }) {
            selectedCategoryId = "all"
        }
    }

    // Bu şantiyeye EN SON onaylandığı andan ÖNCEKİ görevleri gizler — izin/fiş/canlı akışta
    // zaten uygulanan aynı kural (bkz. workspaceJoinCutoff), Görevler ekranının kendi bağımsız
    // Firestore dinleyicileri (tasks/allTasks) için burada da uygulanıyor.
    val joinCutoff = remember(user.workspaceId, user.workspaceJoinedAt) { workspaceJoinCutoff(user) }

    // ── Seçili kategorinin görev dinleyicisi ──────────────────────────────────
    DisposableEffect(workspaceId, selectedProjectId, selectedCategoryId, refreshKey) {
        if (selectedProjectId.isNotBlank() && selectedCategoryId.isNotBlank() && selectedCategoryId != "all") {
            val dispose = repo.observeTasks(workspaceId, selectedProjectId, selectedCategoryId) { list: List<Task> ->
                tasks = list.filter { it.createdAt >= joinCutoff }
            }
            onDispose { dispose() }
        } else {
            tasks = emptyList()
            onDispose { }
        }
    }

    // ── Tüm görevler (işçi ve genel liste için) ────────────────────────────────
    if (workspaceTasks != null) {
        LaunchedEffect(workspaceTasks, joinCutoff) {
            allTasks = workspaceTasks.filter { it.createdAt >= joinCutoff }
        }
    } else {
        LaunchedEffect(workspaceId, refreshKey) {
            repo.observeAllTasks(workspaceId) { all: List<Task> -> allTasks = all.filter { it.createdAt >= joinCutoff } }
        }
    }

    // ── Bildirimden gelen hedef görev: proje/kategori/sekmeyi otomatik ayarla ──
    // "all" (Tümü) kategorisi seçilir çünkü filteredTasks o durumda zaten workspace-wide
    // yüklü allTasks'tan türer (allTasksInProject) — ayrı bir kategori dinleyicisinin
    // (observeTasks) tamamlanmasını beklemeye gerek kalmaz, kart hemen listede belirir.
    var localTargetTaskId by remember { mutableStateOf<String?>(null) }
    var localAutoOpenSorun by remember { mutableStateOf(false) }
    var localAutoOpenMessages by remember { mutableStateOf(false) }
    var localTargetProjectId by remember { mutableStateOf<String?>(null) }
    var localTargetCategoryId by remember { mutableStateOf<String?>(null) }
    var localTargetEventId by remember { mutableStateOf<String?>(null) }
    val taskListState = rememberLazyListState()
    LaunchedEffect(targetTaskId, targetTaskProjectId, targetTaskCategoryId, targetTaskEventId, allTasks) {
        val target = targetTaskId ?: return@LaunchedEffect
        val t = com.astrag.mobile.web.domain.findNotificationTask(allTasks, target, targetTaskProjectId, targetTaskCategoryId) ?: return@LaunchedEffect
        localTargetTaskId = target
        localAutoOpenSorun = targetTaskAutoOpenSorun
        localAutoOpenMessages = targetTaskAutoOpenMessages
        localTargetProjectId = t.projectId
        localTargetCategoryId = t.categoryId
        localTargetEventId = targetTaskEventId
        selectedProjectId = t.projectId
        selectedCategoryId = "all"
        activeTab = if (t.status == "completed") 1 else 0
        onTargetTaskConsumed()
    }

    // projectId -> Proje adı: workspace çapında (tek projeyle sınırlı değil, observeProjects tüm
    // projeleri getirir) — Excel'deki "Proje" sütunu ve "Genel" (çoklu proje) dışa aktarma için.
    val projectNameById = remember(projectDocs) { projectDocs.associate { it.id to it.name } }

    // ── Dinamik Kategori Adı Eşleme (Kategori ismi değiştiğinde Excel ve UI'da güncellenmesi için) ──
    val resolvedTasks = remember(tasks, categories, projectNameById) {
        tasks.map { t ->
            val catName = categories.firstOrNull { it.id == t.categoryId }?.name ?: t.category
            val projName = projectNameById[t.projectId] ?: t.projectName
            if (t.category != catName || t.projectName != projName) t.copy(category = catName, projectName = projName) else t
        }
    }

    // Seçili projenin TÜM görevleri (kategori bazında değil, "Tümü" seçiliyken kullanılır) —
    // Task artık kendi projectId'sini taşıdığı için kategori ID listesi kesişimine gerek yok.
    val allTasksInProject = remember(allTasks, selectedProjectId, categories, projectNameById) {
        allTasks.filter { it.projectId == selectedProjectId }.map { t ->
            val catName = categories.firstOrNull { it.id == t.categoryId }?.name ?: t.category
            val projName = projectNameById[t.projectId] ?: t.projectName
            if (t.category != catName || t.projectName != projName) t.copy(category = catName, projectName = projName) else t
        }
    }

    val allTasksInCategory = remember(allTasksInProject, selectedCategoryId) {
        allTasksInProject.filter { it.categoryId == selectedCategoryId }
    }

    // "Genel" (tüm projeler) dışa aktarma bunu kullanır — kategori adı yalnız SEÇİLİ projenin
    // Kategoriler'i yüklüyken çözülebildiğinden (categories tek projeye özel), farklı projelerdeki
    // görevlerin kategori adı dokümanda son yazılan haliyle kalır; Proje adı ise HER zaman çözülür.
    val allTasksResolved = remember(allTasks, projectNameById) {
        allTasks.map { t ->
            val projName = projectNameById[t.projectId] ?: t.projectName
            if (t.projectName != projName) t.copy(projectName = projName) else t
        }
    }

    val projects = remember(projectDocs) { projectDocs.map { it.name }.sorted() }

    // ── Filtrelenmiş görevler ─────────────────────────────────────────────────
    val filteredTasks: List<Task> = remember(resolvedTasks, allTasksInProject, user.email, user.role, activeTab, selectedCategoryId) {
        val source = if (selectedCategoryId.isBlank() || selectedCategoryId == "all") {
            allTasksInProject
        } else {
            resolvedTasks
        }
        val base = if (canAssign) source
        else source.filter { task ->
            task.assignees.any { it.isActive && it.email.equals(user.email, ignoreCase = true) } ||
            (task.assignees.none { it.isActive } && task.assigneeEmail.equals(user.email, ignoreCase = true))
        }

        when (activeTab) {
            0    -> base.filter { it.status != "completed" }
            1    -> base.filter { it.status == "completed" }
            else -> base
        }
    }

    // Hedef görev listeye girer girmez ona kaydır (proje/kategori/sekme zaten yukarıdaki
    // efektle ayarlandı; filteredTasks bu değişikliği yansıtınca burası tetiklenir).
    LaunchedEffect(localTargetTaskId, filteredTasks) {
        val target = localTargetTaskId ?: return@LaunchedEffect
        val index = filteredTasks.indexOfFirst { it.id == target && it.projectId == localTargetProjectId && it.categoryId == localTargetCategoryId }
        if (index >= 0) {
            taskListState.animateScrollToItem(index)
        }
    }

    val displayCategories = remember(categories, selectedProjectId) {
        listOf(TaskCategory(id = "all", projectId = selectedProjectId, name = Localization.t("Tümü", lang))) + categories
    }

    val selectedCategory = remember(categories, selectedCategoryId) {
        categories.firstOrNull { it.id == selectedCategoryId }
    }

    // ── Dialoglar ─────────────────────────────────────────────────────────────
    if (showAddProject) {
        AddProjectDialog(
            lang      = lang,
            isTaken   = { name -> isEntityNameTaken(name, projectDocs.map { it.id to it.name }) },
            onAdd     = { name ->
                pendingSelectProjectName = name.trim()
                repo.addProject(workspaceId, name) { ok, err ->
                    if (!ok) {
                        pendingSelectProjectName = null
                        snackMessage = "${Localization.t("Hata:", lang)} $err"
                    }
                }
            },
            onDismiss = { showAddProject = false }
        )
    }

    if (showAddCategory) {
        AddCategoryDialog(
            lang      = lang,
            isTaken   = { name -> isEntityNameTaken(name, categories.map { it.id to it.name }) },
            onAdd     = { name ->
                repo.addCategory(workspaceId, selectedProjectId, name) { ok, err ->
                    if (!ok) snackMessage = "${Localization.t("Hata:", lang)} $err"
                }
            },
            onDismiss = { showAddCategory = false }
        )
    }

    if (showNoCategoryWarning) {
        AlertDialog(
            onDismissRequest = { showNoCategoryWarning = false },
            title = { Text(Localization.t("Kategori Gerekli", lang), fontWeight = FontWeight.Bold) },
            text = { Text(Localization.t("Görev verebilmek için önce en az bir görev kategorisi eklemeniz gerekli.", lang)) },
            confirmButton = {
                Button(onClick = {
                    showNoCategoryWarning = false
                    showAddCategory = true
                }) {
                    Text(Localization.t("Kategori Ekle", lang))
                }
            },
            dismissButton = {
                TextButton(onClick = { showNoCategoryWarning = false }) {
                    Text(Localization.t("Tamam", lang))
                }
            }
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
                repo.saveTask(workspaceId, selectedProjectId, catId, task) { ok: Boolean, err: String? ->
                    snackMessage = if (ok) Localization.t("Görev oluşturuldu.", lang) else "${Localization.t("Hata:", lang)} $err"
                }
                val assigneeNames = task.assignees.map { it.name }.filter { it.isNotBlank() }
                if (assigneeNames.isNotEmpty()) {
                    onLogActivity("task_given", "${user.name} ${user.surname} '${task.title}' görevini ${assigneeNames.joinToString(", ")} kişisine verdi", user.email)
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
            onDownload = {
                val exportList = when {
                    exportGeneral               -> allTasksResolved
                    selectedCategoryId == "all" -> allTasksInProject
                    else                        -> allTasksInCategory
                }
                exporter.download(exportList)
                showExportDialog = false
            },
            onDismiss = { showExportDialog = false }
        )
    }

    // ── Kategori Sil onay dialogu ──────────────────────────────────────────────
    categoryToDelete?.let { cat ->
        AlertDialog(
            onDismissRequest = { categoryToDelete = null },
            title   = { Text(Localization.t("Kategoriyi Sil", lang)) },
            text    = { Text(Localization.t("\"${cat.name}\" kategorisini ve altındaki TÜM görevleri kalıcı olarak silmek istediğinize emin misiniz? Bu işlem geri alınamaz.", lang)) },
            confirmButton = {
                TextButton(onClick = {
                    repo.deleteCategory(workspaceId, cat.projectId, cat.id) { ok, err ->
                        snackMessage = if (ok) "\"${cat.name}\" ${Localization.t("silindi.", lang)}" else "${Localization.t("Hata:", lang)} $err"
                        if (ok && selectedCategoryId == cat.id) {
                            selectedCategoryId = categories.firstOrNull { it.id != cat.id }?.id ?: "all"
                        }
                    }
                    categoryToDelete = null
                }) { Text(Localization.t("Sil", lang), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { categoryToDelete = null }) { Text(Localization.t("İptal", lang)) }
            }
        )
    }

    // ── Kategori Yeniden Adlandır dialogu ─────────────────────────────────────
    // Kategori ID'si SABİT kalır (bkz. TasksRepository.android.kt) — rename yalnız name alanını
    // günceller, selectedCategoryId'nin değişmesine gerek yok.
    categoryToRename?.let { cat ->
        var newCatName by remember(cat.id) { mutableStateOf(cat.name) }
        val catNameTaken = isEntityNameTaken(newCatName, categories.map { it.id to it.name }, exceptId = cat.id)
        AlertDialog(
            onDismissRequest = { categoryToRename = null },
            title   = { Text(Localization.t("Kategoriyi Adlandır", lang)) },
            text    = {
                OutlinedTextField(
                    value         = newCatName,
                    onValueChange = { newCatName = it },
                    label         = { Text(Localization.t("Yeni İsim", lang)) },
                    isError       = catNameTaken,
                    supportingText = if (catNameTaken) {
                        { Text(Localization.t("Bu isimde bir kategori zaten var.", lang)) }
                    } else null,
                    singleLine    = true,
                    modifier      = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = newCatName.isNotBlank() && newCatName.trim() != cat.name && !catNameTaken,
                    onClick = {
                        val trimmedCat = newCatName.trim()
                        repo.renameCategory(workspaceId, cat.projectId, cat.id, trimmedCat) { ok, err ->
                            snackMessage = if (ok) Localization.t("\"${cat.name}\" → \"$trimmedCat\" olarak güncellendi.", lang) else "${Localization.t("Hata:", lang)} $err"
                        }
                        categoryToRename = null
                    }
                ) { Text(Localization.t("Kaydet", lang)) }
            },
            dismissButton = {
                TextButton(onClick = { categoryToRename = null }) { Text(Localization.t("İptal", lang)) }
            }
        )
    }

    // ── Proje Sil onay dialogu ───────────────────────────────────────────────
    // Projenin TÜM kategorilerini ve o kategorilerin TÜM görevlerini (kanıt/sohbet fotoğrafları
    // dahil) kalıcı olarak siler — cascade mantığı artık repo.deleteProject içinde.
    projectToDelete?.let { proj ->
        AlertDialog(
            onDismissRequest = { projectToDelete = null },
            title   = { Text(Localization.t("Projeyi Sil", lang)) },
            text    = { Text(Localization.t("\"${proj.name}\" projesini, altındaki TÜM kategorileri ve görevleri kalıcı olarak silmek istediğinize emin misiniz? Bu işlem geri alınamaz.", lang)) },
            confirmButton = {
                TextButton(onClick = {
                    repo.deleteProject(workspaceId, proj.id) { ok, err ->
                        snackMessage = if (ok) "\"${proj.name}\" ${Localization.t("silindi.", lang)}" else "${Localization.t("Hata:", lang)} $err"
                    }
                    if (selectedProjectId == proj.id) selectedProjectId = ""
                    projectToDelete = null
                }) { Text(Localization.t("Sil", lang), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { projectToDelete = null }) { Text(Localization.t("İptal", lang)) }
            }
        )
    }

    // ── Proje Yeniden Adlandır dialogu ────────────────────────────────────────
    // Proje ID'si SABİT kalır — rename yalnız name alanını günceller, kategorilerin (kendi
    // adlarına proje adı hiç karışmadığı için) dokunulmasına gerek yok.
    projectToRename?.let { proj ->
        var newProjName by remember(proj.id) { mutableStateOf(proj.name) }
        val projNameTaken = isEntityNameTaken(newProjName, projectDocs.map { it.id to it.name }, exceptId = proj.id)
        AlertDialog(
            onDismissRequest = { projectToRename = null },
            title   = { Text(Localization.t("Projeyi Adlandır", lang)) },
            text    = {
                OutlinedTextField(
                    value         = newProjName,
                    onValueChange = { newProjName = it },
                    label         = { Text(Localization.t("Yeni İsim", lang)) },
                    isError       = projNameTaken,
                    supportingText = if (projNameTaken) {
                        { Text(Localization.t("Bu isimde bir proje zaten var.", lang)) }
                    } else null,
                    singleLine    = true,
                    modifier      = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = newProjName.isNotBlank() && newProjName.trim() != proj.name && !projNameTaken,
                    onClick = {
                        val trimmedNew = newProjName.trim()
                        repo.renameProject(workspaceId, proj.id, trimmedNew) { ok, err ->
                            snackMessage = if (ok) Localization.t("\"${proj.name}\" → \"$trimmedNew\" olarak güncellendi.", lang) else "${Localization.t("Hata:", lang)} $err"
                        }
                        projectToRename = null
                    }
                ) { Text(Localization.t("Kaydet", lang)) }
            },
            dismissButton = {
                TextButton(onClick = { projectToRename = null }) { Text(Localization.t("İptal", lang)) }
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
                    text       = if (selectedProject.isNotBlank()) selectedProject else Localization.t("Görevlendirmeler", lang),
                    fontSize   = 23.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color      = MaterialTheme.colorScheme.primary,
                    maxLines   = 1,
                    overflow   = TextOverflow.Ellipsis,
                    modifier   = Modifier.weight(1f)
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

            // ── Proje Seçim Satırı ──────────────────────────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    OutlinedButton(
                        onClick        = { showProjectDropdown = true },
                        shape          = RoundedCornerShape(8.dp),
                        modifier       = Modifier.height(38.dp).widthIn(max = 180.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text     = if (selectedProject.isNotBlank()) selectedProject else Localization.t("Proje Seç", lang),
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
                        expanded         = showProjectDropdown,
                        onDismissRequest = { showProjectDropdown = false }
                    ) {
                        projectDocs.sortedBy { it.name }.forEach { proj ->
                            val isSelected = proj.id == selectedProjectId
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
                                            Text(proj.name, fontSize = 14.sp, modifier = Modifier.weight(1f))
                                        }
                                        if (canManageProjects) {
                                            Box {
                                                IconButton(
                                                    onClick  = { projContextMenuId = proj.id },
                                                    modifier = Modifier.size(28.dp)
                                                ) {
                                                    Icon(
                                                        Icons.Default.MoreVert,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                                DropdownMenu(
                                                    expanded         = projContextMenuId == proj.id,
                                                    onDismissRequest = { projContextMenuId = null }
                                                ) {
                                                    DropdownMenuItem(
                                                        text    = { Text(Localization.t("Yeniden Adlandır", lang), fontSize = 13.sp) },
                                                        onClick = {
                                                            projContextMenuId    = null
                                                            showProjectDropdown  = false
                                                            projectToRename      = proj
                                                        },
                                                        leadingIcon = {
                                                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        }
                                                    )
                                                    DropdownMenuItem(
                                                        text    = { Text(Localization.t("Sil", lang), fontSize = 13.sp, color = MaterialTheme.colorScheme.error) },
                                                        onClick = {
                                                            projContextMenuId    = null
                                                            showProjectDropdown  = false
                                                            projectToDelete      = proj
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
                                    selectedProjectId = proj.id
                                    showProjectDropdown = false
                                }
                            )
                        }
                    }
                }

                if (canManageProjects) {
                    OutlinedButton(
                        onClick        = { showAddProject = true },
                        shape          = RoundedCornerShape(8.dp),
                        modifier       = Modifier.height(38.dp).width(130.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(Localization.t("Proje Ekle", lang), fontSize = 13.sp, maxLines = 1)
                    }
                }
            }

            if (selectedProject.isBlank()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text     = Localization.t("Henüz proje yok. \"Proje Ekle\" ile projenizi oluşturun.", lang),
                        color    = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(24.dp)
                    )
                }
            } else {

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
                    val categoryButtonText = when {
                        selectedCategory != null    -> selectedCategory.name
                        selectedCategoryId == "all" -> Localization.t("Tümü", lang)
                        else                        -> Localization.t("Kategori", lang)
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
                                            if (isReal && canManageProjects) {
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
                                                            text    = { Text(Localization.t("Yeniden Adlandır", lang), fontSize = 13.sp) },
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
                                                            text    = { Text(Localization.t("Sil", lang), fontSize = 13.sp, color = MaterialTheme.colorScheme.error) },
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

                    if (canManageProjects) {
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
                        onClick        = {
                            showCategoryDropdown = false
                            if (categories.isEmpty()) showNoCategoryWarning = true else showCreateTask = true
                        },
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
                                Localization.t("Bu projede henüz kategori yok. Yöneticinizden kategori oluşturmasını isteyin.", lang)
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
                        state             = taskListState,
                        modifier          = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding    = PaddingValues(vertical = 10.dp)
                    ) {
                        // Eski görevlerin kimliği başlıktı; farklı kategorilerde aynı başlık olabildiğinden
                        // anahtar proje+kategori+kimlikten oluşur (aynı anahtar listeyi çökertir).
                        items(filteredTasks, key = { "${it.projectId}/${it.categoryId}/${it.id}" }) { task ->
                            TaskCard(
                                task        = task,
                                currentUser = user,
                                lang        = lang,
                                repo        = repo,
                                workspaceId = workspaceId,
                                workspaceName = workspaceName,
                                projectId   = task.projectId,
                                categoryId  = task.categoryId,
                                projectName = selectedProject,
                                canAssign   = canAssign,
                                workspaceUsers = workspaceUsers,
                                onDelete    = { t ->
                                    repo.deleteTask(workspaceId, t.projectId, t.categoryId, t.id) { ok, err ->
                                        snackMessage = if (ok) Localization.t("Görev silindi.", lang)
                                        else "${Localization.t("Görev silinemedi:", lang)} $err"
                                    }
                                },
                                onSnack     = { snackMessage = it },
                                onLogActivity = onLogActivity,
                                highlightTaskId = localTargetTaskId?.takeIf { task.projectId == localTargetProjectId && task.categoryId == localTargetCategoryId },
                                autoOpenSorun = localAutoOpenSorun,
                                autoOpenMessages = localAutoOpenMessages,
                                highlightEventId = localTargetEventId
                            )
                        }
                    }
                }
            }
            } // selectedProject.isNotBlank() else bloğu sonu
        }
    }
}

// ════════════════════════════════════════════════════════════════════════════
// TaskCard
// ════════════════════════════════════════════════════════════════════════════

@Composable
internal fun TaskCard(
    task        : Task,
    currentUser : User,
    lang        : String,
    repo        : TasksRepository,
    workspaceId : String,
    workspaceName: String,
    projectId   : String,
    categoryId  : String,
    // Kart basliginin altinda "Proje: ..." satirinda gosterilecek proje adi (goruntu amacli,
    // sorgu icin projectId zaten var).
    projectName : String,
    canAssign   : Boolean,
    workspaceUsers: List<User>,
    onDelete    : (Task) -> Unit,
    onSnack     : (String) -> Unit,
    onLogActivity: (String, String, String) -> Unit,
    // Bildirim panelinden "bu görev cardına git" tıklamasıyla gelen hedef görev ID'si — yalnız
    // eşleşen kart kendini bir kez açar/işaretler (bkz. autoOpenHandled guard'ı aşağıda).
    highlightTaskId: String? = null,
    // true ise VE highlightTaskId bu karta denk geliyorsa Sorun diyaloğu otomatik açılır (yalnız
    // gerçek "sorun bildirildi" bildirimi için) — diğer görev bildirimlerinde yalnız karta
    // gidilir, ekstra bir şey açılmaz.
    autoOpenSorun: Boolean = false,
    autoOpenMessages: Boolean = false,
    highlightEventId: String? = null
) {
    val isCompleted = task.status == "completed"
    val isBlocked   = task.status == "blocked"
    val isReview    = task.status == "review"
    val isRevision  = task.status == "revision"
    // Eski tek atama + yeni çoklu atama kontrolü
    val isAssignee  = task.assignees.any { it.isActive && it.email.equals(currentUser.email, ignoreCase = true) }
                   || (task.assignees.none { it.isActive } && task.assigneeEmail.equals(currentUser.email, ignoreCase = true))
    // NOT: canAssign (görev VEREBİLME yetkisi) burada aranmaz — formen hem görev verebilen hem
    // de görev alabilen bir rol; kendisine görev verildiğinde onu düzenleyebilmesi gerekir.
    // Mühendis bir göreve çalışan olarak eklenebilir ama ilerleme kaydedemez — yalnız formen ve
    // işçi ilerleme (miktar/not) girip "Kaydet"/"Tamamla" yapabilir.
    val canEdit     = isAssignee && (currentUser.role == "foreman" || currentUser.role == "worker") &&
        !isCompleted && !isBlocked && !isReview && !isRevision
    // Mühendis ilerlemeye katkıda bulunamadığı için (yukarıdaki canEdit kısıtı), katkı
    // dökümlerinde de görünmez.
    fun isEngineerAssignee(a: TaskAssignee): Boolean =
        workspaceUsers.firstOrNull { it.email.equals(a.email, ignoreCase = true) }?.role == "engineer"

    var showDashboard      by remember { mutableStateOf(false) }
    var showSorun          by remember { mutableStateOf(false) }
    var showDelete         by remember { mutableStateOf(false) }
    var showRevisionDialog by remember { mutableStateOf(false) }
    var showProgressFeed   by remember { mutableStateOf(false) }
    var showAddAssigneeDialog by remember { mutableStateOf(false) }
    var showAssigneesInfo by remember { mutableStateOf(false) }

    // Open a notification destination once per event; a later message about the
    // same task may open the conversation again after the user closed it.
    var autoOpenHandledFor by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(highlightTaskId, highlightEventId, task.id) {
        val openingId = highlightEventId ?: task.id
        if (highlightTaskId != null && highlightTaskId == task.id && autoOpenHandledFor != openingId) {
            autoOpenHandledFor = openingId
            if (autoOpenMessages) {
                showSorun = false
                showProgressFeed = true
            } else if (autoOpenSorun) {
                showProgressFeed = false
                showSorun = true
            }
        }
    }

    val localStore = rememberLocalStore()
    var lastReadAt by remember(task.id) { mutableStateOf(localStore.loadTaskMessageReadAt(currentUser.email, task.id)) }
    val hasUnreadMessage = task.lastMessageAt > 0L &&
        !task.lastMessageByEmail.equals(currentUser.email, ignoreCase = true) &&
        task.lastMessageAt > lastReadAt

    // Inline düzenleme (işçi alanı) - Her seferinde girilen yeni miktar eski miktarın üstüne eklenir
    var editValue by remember(task.id) {
        mutableStateOf("")
    }
    var editNote  by remember(task.id) { mutableStateOf("") }
    var isSaving  by remember { mutableStateOf(false) }
    var isUploadingCompletion by remember { mutableStateOf(false) }

    // Tamamlama kanıt fotoğrafı yükleme tarayıcısı
    val completionScanner = rememberCameraLauncher { imagePath ->
        if (imagePath != null) {
            isUploadingCompletion = true
            repo.uploadEvidencePhoto(workspaceId, workspaceName, projectId, categoryId, task.id, task.status, imagePath, "tamamlanan_görevler") { url, err ->
                isUploadingCompletion = false
                if (url != null) {
                    val updatedWithPhoto = task.copy(
                        evidencePhotoUrl = url,
                        resolvedByName   = "",
                        resolvedByEmail  = "",
                        resolvedAt       = ""
                    )
                    repo.updateTask(workspaceId, projectId, categoryId, task, updatedWithPhoto) { _, _ -> }
                    onSnack(Localization.t("Tamamlama fotoğrafı yüklendi ✓", lang))
                } else {
                    onSnack("${Localization.t("Fotoğraf yüklenemedi:", lang)} $err")
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxWidth()) {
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text       = task.title,
                        fontWeight = FontWeight.Bold,
                        fontSize   = 15.sp,
                        color      = when {
                            isCompleted            -> Color(0xFF2E7D32)
                            task.status == "blocked" -> Color(0xFFB71C1C)
                            else                   -> MaterialTheme.colorScheme.onSurface
                        }
                    )
                    if (projectName.isNotBlank()) {
                        Text(
                            text     = "${Localization.t("Proje", lang)}: $projectName",
                            fontSize = 10.sp,
                            color    = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (task.category.isNotBlank()) {
                        Text(
                            text     = "${Localization.t("Kategori", lang)}: ${task.category}",
                            fontSize = 10.sp,
                            color    = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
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
                            text       = priorityLabel(task.priority, lang),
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
                                contentDescription = Localization.t("Sil", lang),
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
                    val activeAssignees = task.assignees.filter { it.isActive }
                    if (activeAssignees.size > 1) {
                        // Birden fazla çalışan: minik "N Çalışan" butonu — katkı dökümünü popup'ta gösterir.
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                                .clickable { showAssigneesInfo = true }
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = Localization.t("${activeAssignees.size} Çalışan", lang),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    } else {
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

                    if (canAssign && !isCompleted) {
                        Spacer(Modifier.width(2.dp))
                        Text(
                            text = "➕",
                            fontSize = 11.sp,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { showAddAssigneeDialog = true }
                                .padding(2.dp)
                        )
                    }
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

            // ── Konum ─────────────────────────────────────────────────────
            if (task.location.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text     = "📍 ${task.location}",
                    fontSize = 12.sp,
                    color    = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // ── Görevi Veren ─────────────────────────────────────────────
            // Everyone who can view the task sees who assigned it, including self-assignment.
            if (task.creatorEmail.isNotBlank() || task.creatorName.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                val creatorIsMe = task.creatorEmail.equals(currentUser.email, ignoreCase = true)
                val creator = if (creatorIsMe) Localization.t("Sen", lang)
                    else task.creatorName.ifBlank { task.creatorEmail }
                val creatorRoleLabel = if (task.creatorRole.isNotBlank()) " (${roleDisplayName(task.creatorRole, lang)})" else ""
                Text(
                    text     = "${Localization.t("Görev Veren", lang)}: $creator$creatorRoleLabel",
                    fontSize = 12.sp,
                    color    = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            val activePeople = task.assignees.filter { it.isActive }
            val assignedNames = if (activePeople.isNotEmpty()) activePeople.joinToString(", ") {
                if (it.email.equals(currentUser.email, ignoreCase = true)) Localization.t("Sen", lang)
                else it.name.ifBlank { it.email }
            } else if (task.assigneeEmail.equals(currentUser.email, ignoreCase = true)) Localization.t("Sen", lang)
            else task.assigneeName.ifBlank { task.assigneeEmail }
            if (assignedNames.isNotBlank()) {
                Text(
                    text = "${Localization.t("Atanan", lang)}: $assignedNames",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(8.dp))

            // ── Sayısal ilerleme (işçi: düzenlenebilir | yönetici: sadece okunur) ──
            if (task.isNumerical && task.targetValue > 0.0 && !isCompleted) {
                if (canEdit) {
                    OutlinedTextField(
                        value         = editValue,
                        onValueChange = { editValue = it },
                        label         = { Text(Localization.t("Eklenecek Miktar (${task.unit})", lang), fontSize = 11.sp) },
                        placeholder   = {
                            val myContrib = task.assignees.find {
                                it.email.equals(currentUser.email, ignoreCase = true)
                            }?.contributedValue ?: task.currentValue
                            Text(Localization.t("Katkın: ${donutFmtCard(myContrib)} / Toplam: ${donutFmtCard(task.currentValue)} / Hedef: ${donutFmtCard(task.targetValue)} ${task.unit}", lang))
                        },
                        singleLine    = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier      = Modifier.fillMaxWidth(),
                        textStyle     = androidx.compose.ui.text.TextStyle(fontSize = 14.sp)
                    )
                    Spacer(Modifier.height(4.dp))
                    OutlinedTextField(
                        value         = editNote,
                        onValueChange = { editNote = it },
                        label         = { Text(Localization.t("Not / Açıklama", lang), fontSize = 11.sp) },
                        singleLine    = true,
                        modifier      = Modifier.fillMaxWidth(),
                        textStyle     = androidx.compose.ui.text.TextStyle(fontSize = 14.sp)
                    )
                    Spacer(Modifier.height(6.dp))
                    Button(
                        onClick = {
                            val addedVal = editValue.replace(',', '.').toDoubleOrNull() ?: 0.0
                            if (addedVal <= 0.0) {
                                onSnack(Localization.t("Sıfırdan büyük bir miktar girin.", lang))
                                return@Button
                            }
                            val (y, m, d) = currentDate()
                            val today = "${d.toString().padStart(2, '0')}.${m.toString().padStart(2, '0')}.$y"

                            // Kendi katkısını güncelle, diğerlerini koru
                            val updatedAssignees = if (task.assignees.isNotEmpty()) {
                                val existing = task.assignees.find {
                                    it.email.equals(currentUser.email, ignoreCase = true)
                                }
                                val myNewValue = (existing?.contributedValue ?: 0.0) + addedVal
                                task.assignees.map { a ->
                                    if (a.email.equals(currentUser.email, ignoreCase = true))
                                        a.copy(contributedValue = myNewValue, note = editNote)
                                    else a
                                }
                            } else emptyList()

                            // Toplam = tüm assignee'lerin katkısı (yoksa eski davranış)
                            val newVal = if (updatedAssignees.isNotEmpty())
                                updatedAssignees.sumOf { it.contributedValue }
                            else
                                task.currentValue + addedVal

                            val newStatus = when {
                                task.targetValue > 0.0 && newVal >= task.targetValue -> "review"
                                newVal > 0.0              -> "in_progress"
                                else                      -> task.status
                            }
                            val updated = task.copy(
                                currentValue = newVal,
                                status       = newStatus,
                                note         = editNote,
                                assignees    = updatedAssignees,
                                startedAt    = if (task.startedAt.isBlank() && newVal > 0.0) today else task.startedAt
                            )
                            isSaving = true
                            repo.updateTask(workspaceId, projectId, categoryId, task, updated) { ok, err ->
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
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        // Toplam ilerleme çubuğu
                        Row(
                            modifier              = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text  = "📊 Toplam: ${donutFmtCard(task.currentValue)} / ${donutFmtCard(task.targetValue)} ${task.unit}",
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
                            modifier       = Modifier.fillMaxWidth().padding(top = 2.dp).clip(RoundedCornerShape(3.dp)),
                            color          = if (isCompleted) Color(0xFF4CAF50) else MaterialTheme.colorScheme.primary,
                            trackColor     = MaterialTheme.colorScheme.surfaceVariant
                        )
                        // Kişi bazlı katkı dökümü (çoklu atama varsa) — mühendis katkı yapamadığı için listede yok
                        val contributingAssignees = task.assignees.filterNot { isEngineerAssignee(it) }
                        if (contributingAssignees.size > 1) {
                            Spacer(Modifier.height(4.dp))
                            val activeCount = contributingAssignees.count { it.isActive }
                            contributingAssignees.forEach { a ->
                                val myContrib = a.contributedValue
                                val pct = if (task.targetValue > 0.0)
                                    (myContrib / task.targetValue * 100).toInt().coerceIn(0, 100)
                                else 0
                                val isMe = a.email.equals(currentUser.email, ignoreCase = true)
                                val isActive = a.isActive
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            if (isMe && isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.05f)
                                            else Color.Transparent,
                                            RoundedCornerShape(4.dp)
                                        )
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                                                else Color.LightGray.copy(alpha = 0.5f)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            a.name.firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                                            fontSize = 9.sp, fontWeight = FontWeight.Bold,
                                            color = if (isActive) MaterialTheme.colorScheme.primary else Color.Gray
                                        )
                                    }
                                    val displayName = run {
                                        val first = a.name.split(" ").firstOrNull() ?: a.name
                                        val suffix = when {
                                            isMe && isActive -> " (${Localization.t("Sen", lang)})"
                                            isMe && !isActive -> " (${Localization.t("Sen/Ayrıldı", lang)})"
                                            !isActive -> " (${Localization.t("Ayrıldı", lang)})"
                                            else -> ""
                                        }
                                        "$first$suffix"
                                    }
                                    Text(
                                        text = displayName,
                                        fontSize = 11.sp,
                                        fontWeight = if (isMe && isActive) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isActive) MaterialTheme.colorScheme.onSurface else Color.Gray,
                                        style = if (isActive) androidx.compose.ui.text.TextStyle.Default else androidx.compose.ui.text.TextStyle(
                                            textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "${donutFmtCard(myContrib)} ${task.unit}",
                                        fontSize = 11.sp,
                                        color = if (isActive) MaterialTheme.colorScheme.onSurfaceVariant else Color.Gray
                                    )
                                    Text(
                                        text = "%$pct",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isActive) MaterialTheme.colorScheme.primary else Color.Gray
                                    )
                                    
                                    // Yetkili kişi aktif çalışanı görevden çıkarabilir (en az 1 aktif çalışan kalmak şartıyla)
                                    if (canAssign && isActive && activeCount > 1) {
                                        IconButton(
                                            onClick = {
                                                val updatedAssignees = task.assignees.map {
                                                    if (it.email.equals(a.email, ignoreCase = true)) {
                                                        it.copy(isActive = false)
                                                    } else it
                                                }
                                                val firstAssignee = updatedAssignees.firstOrNull { it.isActive } ?: return@IconButton
                                                val updatedAssigneeName = if (updatedAssignees.count { it.isActive } > 1) {
                                                    val firstName = firstAssignee.name.split(" ").firstOrNull() ?: firstAssignee.name
                                                    "$firstName + ${updatedAssignees.count { it.isActive } - 1} kişi"
                                                } else {
                                                    firstAssignee.name
                                                }
                                                val updatedTask = task.copy(
                                                    assignees = updatedAssignees,
                                                    assigneeEmail = firstAssignee.email,
                                                    assigneeName = updatedAssigneeName
                                                )
                                                repo.updateTask(workspaceId, projectId, categoryId, task, updatedTask) { success, msg ->
                                                    if (success) {
                                                        onLogActivity("task_assignee_removed", "${currentUser.name} '${task.title}' görevinden ${a.name} çalışanını çıkardı", currentUser.email)
                                                        onSnack(Localization.t("Çalışan görevden çıkarıldı.", lang))
                                                    } else {
                                                        onSnack(msg ?: Localization.t("Hata oluştu.", lang))
                                                    }
                                                }
                                            },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = Localization.t("Görevden Çıkar", lang),
                                                tint = Color(0xFFD32F2F),
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (canEdit) {
                // Sayısal olmayan görevde işçi not girebilir
                OutlinedTextField(
                    value         = editNote,
                    onValueChange = { editNote = it },
                    label         = { Text(Localization.t("Not / Açıklama", lang), fontSize = 11.sp) },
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
                            repo.updateTask(workspaceId, projectId, categoryId, task, updated) { ok, _ ->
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
                            repo.updateTask(workspaceId, projectId, categoryId, task, updated) { ok, _ ->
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

            // ── Revize durumu: işçi yetkili notunu görür ve düzeltme gönderir ────────
            if (isRevision && isAssignee) {
                Spacer(Modifier.height(8.dp))
                RevisionFixPanel(
                    task          = task,
                    repo          = repo,
                    workspaceId   = workspaceId,
                    workspaceName = workspaceName,
                    projectId     = projectId,
                    categoryId    = categoryId,
                    lang          = lang,
                    onSnack       = onSnack
                )
            }

            // ── Onay beklerken işçi tamamlama fotoğrafı yükleyebilsin ────────
            if (task.status == "review" && isAssignee) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (task.evidencePhotoUrl.isNotBlank()) {
                        Text(
                            text = "✅ ${Localization.t("Tamamlama fotoğrafı eklendi", lang)}",
                            fontSize = 12.sp,
                            color = Color(0xFF2E7D32),
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Text(
                            text = "📷 ${Localization.t("Tamamlama kanıtı ekleyebilirsiniz", lang)}",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Button(
                        onClick = { completionScanner() },
                        enabled = !isUploadingCompletion,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1565C0)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        if (isUploadingCompletion) {
                            CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = Color.White)
                        } else {
                            Text(
                                text = if (task.evidencePhotoUrl.isNotBlank()) "📸 ${Localization.t("Değiştir", lang)}" else "📸 ${Localization.t("Fotoğraf Ekle", lang)}",
                                fontSize = 12.sp,
                                color = Color.White
                            )
                        }
                    }
                }
                // Fotoğraf önizlemesi (assignee)
                if (task.evidencePhotoUrl.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    EvidencePhotoPreview(url = task.evidencePhotoUrl, label = Localization.t("Tamamlama Fotoğrafı", lang), lang = lang)
                }
            }

            val isCreator = currentUser.email.equals(task.creatorEmail, ignoreCase = true)
            // Onay: Müdür/Yönetici/Mühendis ya da görevi oluşturan ama kendisi görevde ÇALIŞMAYAN kişi.
            // Formen kendine verdiği işi kendisi onaylayamaz (sunucu kuralı da aynı kontrolü yapar).
            val canApprove = canApproveTask(currentUser.role, isCreator, isAssignee)
            if (task.status == "review" && canApprove) {
                Spacer(Modifier.height(10.dp))
                // Fotoğraf varsa onaylayıcıya göster
                if (task.evidencePhotoUrl.isNotBlank()) {
                    EvidencePhotoPreview(url = task.evidencePhotoUrl, label = "📸 ${Localization.t("İşçinin Tamamlama Fotoğrafı", lang)}", lang = lang)
                    Spacer(Modifier.height(8.dp))
                }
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
                                    val today = "${d.toString().padStart(2, '0')}.${m.toString().padStart(2, '0')}.$y"
                                    val updated = task.copy(status = "completed", completedAt = today)
                                    repo.updateTask(workspaceId, projectId, categoryId, task, updated) { ok, _ ->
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
                                onClick = { showRevisionDialog = true },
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

            val canResolve = canApproveTask(currentUser.role, isCreator, isAssignee)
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
                            text       = "⚠️ ${Localization.t("Görevde sorun bildirildi. Sorun çözüldü mü?", lang)}",
                            fontSize   = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color      = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = {
                                val (y, m, d) = currentDate()
                                val today = "${d.toString().padStart(2, '0')}.${m.toString().padStart(2, '0')}.$y"
                                val updated = task.copy(
                                    status           = if (task.currentValue > 0.0) "in_progress" else "pending",
                                    blockedReason    = "",
                                    evidencePhotoUrl = "",
                                    resolvedByName   = currentUser.name,
                                    resolvedByEmail  = currentUser.email,
                                    resolvedAt       = today
                                )
                                repo.updateTask(workspaceId, projectId, categoryId, task, updated) { ok, err ->
                                    if (!ok) onSnack("${Localization.t("Hata:", lang)} $err")
                                    else {
                                        onLogActivity("task_resolved", "${currentUser.name} '${task.title}' görevindeki sorunu çözdü", currentUser.email)
                                        repo.deleteEvidencePhoto(workspaceId, projectId, categoryId, task.id, "sorunlar") { success, deleteErr ->
                                            if (!success && deleteErr != null) {
                                                onSnack("${Localization.t("Fotoğraf silinemedi:", lang)} $deleteErr")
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
                            Text(Localization.t("Sorun Çözüldü", lang), fontSize = 12.sp, color = Color.White)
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

            // ── Üç buton: Dashboard + Günlük + Sorun ──────────────────────────────
            Row(
                modifier              = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick        = { showDashboard = true },
                    modifier       = Modifier.weight(1f),
                    shape          = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(vertical = 6.dp)
                ) {
                    Text("📊", fontSize = 14.sp)
                }
                Box(modifier = Modifier.weight(2.5f)) {
                    Button(
                        onClick        = {
                            showProgressFeed = true
                            if (hasUnreadMessage) {
                                lastReadAt = task.lastMessageAt
                                localStore.saveTaskMessageReadAt(currentUser.email, task.id, task.lastMessageAt)
                            }
                        },
                        modifier       = Modifier.fillMaxWidth(),
                        shape          = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(vertical = 6.dp),
                        colors         = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Text("💬 ${Localization.t("Konuşma", lang)}", fontSize = 12.sp, color = Color.White)
                    }
                    if (hasUnreadMessage) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 4.dp, y = (-4).dp)
                                .size(10.dp)
                                .background(Color(0xFFD32F2F), CircleShape)
                        )
                    }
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
                        text  = if (task.status == "blocked" || task.blockedReason.isNotBlank()) "⚠️ ${Localization.t("Sorun", lang)}" else "⚠️",
                        fontSize = 12.sp,
                        color = Color.White
                    )
                }
            }
        }
    }
    }

    // ── Dialoglar ──────────────────────────────────────────────────────────
    if (showDashboard) {
        TaskDashboardDialog(task = task, lang = lang, onDismiss = { showDashboard = false })
    }

    if (showProgressFeed) {
        ProgressFeedDialog(
            task          = task,
            currentUser   = currentUser,
            repo          = repo,
            workspaceId   = workspaceId,
            workspaceName = workspaceName,
            projectId     = projectId,
            categoryId    = categoryId,
            workspaceUsers = workspaceUsers,
            lang          = lang,
            onDismiss     = { showProgressFeed = false },
            onSnack       = onSnack
        )
    }

    if (showSorun) {
        TaskSorunDialog(
            task          = task,
            // NOT: canAssign (görev VEREBİLME yetkisi) burada aranmaz — formen ve mühendis hem
            // görev verebilen hem de görev alabilen roller; kendilerine görev verildiğinde onlar
            // da "Sorun Bildir" formunu görebilmeli (canEdit'teki aynı ilkeyle tutarlı). Tek şart:
            // bu GÖREVİN gerçek ataması bu kişi mi (isAssignee).
            // İSTİSNA: Mühendis ve Yönetici, kendileri vermediği/kendilerine atanmamış görevler için
            // bile kendi şantiyesindeki her görevde "Sorun Bildir" girdi formunu görebilir (salt-okunur
            // "Sorun Raporu" görünümüne düşmez) — Firestore kuralları zaten canAssignRole (mühendis/
            // yönetici dahil) için bu yazmaya izin veriyor.
            isAssigner    = !isAssignee && currentUser.role != "engineer" && currentUser.role != "manager",
            repo          = repo,
            workspaceId   = workspaceId,
            workspaceName = workspaceName,
            projectId     = projectId,
            categoryId    = categoryId,
            lang          = lang,
            currentUser   = currentUser,
            onSnack       = onSnack,
            onDismiss     = { showSorun = false },
            onLogActivity = onLogActivity
        )
    }

    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title            = { Text(Localization.t("Görevi Sil", lang), fontWeight = FontWeight.Bold) },
            text             = { Text(Localization.t("\"${task.title}\" görevi kalıcı olarak silinecek. Emin misiniz?", lang)) },
            confirmButton    = {
                TextButton(onClick = { onDelete(task); showDelete = false }) {
                    Text(Localization.t("Evet, Sil", lang), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDelete = false }) { Text(Localization.t("İptal", lang)) }
            }
        )
    }

    if (showRevisionDialog) {
        RevisionNoteDialog(
            taskTitle   = task.title,
            lang        = lang,
            onConfirm   = { note ->
                val updated = task.copy(
                    status       = "revision",
                    revisionNote = note,
                    evidencePhotoUrl = "" // Eski tamamlama fotoğrafını temizle
                )
                // Eski tamamlana fotoğrafı Storage'dan sil
                if (task.evidencePhotoUrl.isNotBlank()) {
                    repo.deleteEvidencePhoto(workspaceId, projectId, categoryId, task.id, "tamamlanan_görevler") { _, _ -> }
                }
                repo.updateTask(workspaceId, projectId, categoryId, task, updated) { _, _ -> }
                showRevisionDialog = false
            },
            onDismiss = { showRevisionDialog = false }
        )
    }

    if (showAssigneesInfo) {
        AlertDialog(
            onDismissRequest = { showAssigneesInfo = false },
            title = { Text(Localization.t("Çalışanlar ve Katkıları", lang), fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    task.assignees.filter { it.isActive }.filterNot { isEngineerAssignee(it) }.forEach { a ->
                        Column {
                            Text(a.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            if (task.isNumerical) {
                                val pct = if (task.targetValue > 0.0)
                                    (a.contributedValue / task.targetValue * 100).toInt().coerceIn(0, 100)
                                else 0
                                Text(
                                    "${donutFmtCard(a.contributedValue)} / ${donutFmtCard(task.targetValue)} ${task.unit} (%$pct)",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (a.note.isNotBlank()) {
                                Text(a.note, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    // Toplam
                    if (task.isNumerical) {
                        Spacer(Modifier.height(2.dp))
                        HorizontalDivider()
                        Spacer(Modifier.height(2.dp))
                        val total = task.assignees.filter { it.isActive }.filterNot { isEngineerAssignee(it) }.sumOf { it.contributedValue }
                        Text(
                            "${Localization.t("Toplam:", lang)} ${donutFmtCard(total)} / ${donutFmtCard(task.targetValue)} ${task.unit}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAssigneesInfo = false }) { Text(Localization.t("Kapat", lang)) }
            }
        )
    }

    if (showAddAssigneeDialog) {
        AddAssigneeDialog(
            task = task,
            workspaceUsers = workspaceUsers,
            workspaceId = workspaceId,
            onAdd = { u ->
                val firstAssignee = if (task.assignees.isNotEmpty()) {
                    task.assignees.first()
                } else {
                    TaskAssignee(
                        email = task.assigneeEmail,
                        name = task.assigneeName,
                        contributedValue = task.currentValue,
                        note = task.note
                    )
                }

                val updatedAssignees = if (task.assignees.isNotEmpty()) {
                    task.assignees.toMutableList().apply {
                        add(TaskAssignee(email = u.email, name = "${u.name} ${u.surname}"))
                    }
                } else {
                    listOf(
                        firstAssignee,
                        TaskAssignee(email = u.email, name = "${u.name} ${u.surname}")
                    )
                }

                val updatedAssigneeName = if (updatedAssignees.size > 1) {
                    val firstName = firstAssignee.name.split(" ").firstOrNull() ?: firstAssignee.name
                    "$firstName + ${updatedAssignees.size - 1} kişi"
                } else {
                    firstAssignee.name
                }

                val updatedTask = task.copy(
                    assignees = updatedAssignees,
                    assigneeName = updatedAssigneeName,
                    assigneeEmail = firstAssignee.email
                )

                repo.updateTask(workspaceId, projectId, categoryId, task, updatedTask) { ok, err ->
                    if (ok) {
                        onLogActivity("task_assignee_added", "${currentUser.name} '${task.title}' görevine ${u.name} ${u.surname} çalışanını ekledi", currentUser.email)
                        showAddAssigneeDialog = false
                    } else {
                        onSnack("${Localization.t("Hata:", lang)} $err")
                    }
                }
            },
            lang = lang,
            onDismiss = { showAddAssigneeDialog = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddAssigneeDialog(
    task: Task,
    workspaceUsers: List<User>,
    workspaceId: String,
    lang: String,
    onAdd: (User) -> Unit,
    onDismiss: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    
    val assignedEmails = remember(task.assignees, task.assigneeEmail) {
        if (task.assignees.isNotEmpty()) {
            task.assignees.map { it.email.lowercase() }.toSet()
        } else {
            setOf(task.assigneeEmail.lowercase())
        }
    }
    
    val eligibleUsers = remember(workspaceUsers, assignedEmails, searchQuery, workspaceId) {
        workspaceUsers.filter { user ->
            user.email.lowercase() !in assignedEmails &&
            user.approvedWorkspaceIds.split(",").contains(workspaceId) &&
            (user.role == "worker" || user.role == "foreman" || user.role == "engineer") &&
            ("${user.name} ${user.surname}".contains(searchQuery, ignoreCase = true) ||
             user.email.contains(searchQuery, ignoreCase = true))
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(Localization.t("Göreve Çalışan Ekle", lang), fontWeight = FontWeight.Bold, fontSize = 16.sp)
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(Localization.t("İsim veya E-posta ara...", lang), fontSize = 13.sp) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = Color.LightGray
                    )
                )
                
                if (eligibleUsers.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxWidth().weight(1f).padding(top = 20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(Localization.t("Eklenebilecek çalışan bulunamadı.", lang), fontSize = 12.sp, color = Color.Gray)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(eligibleUsers) { u ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onAdd(u) }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = u.name.firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${u.name} ${u.surname}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    Text(u.email, fontSize = 11.sp, color = Color.Gray)
                                }
                                Text(
                                    text = when(u.role) {
                                        "worker" -> Localization.t("İşçi", lang)
                                        "foreman" -> Localization.t("Formen", lang)
                                        "engineer" -> Localization.t("Müh.", lang)
                                        else -> u.role
                                    },
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            HorizontalDivider(color = Color.LightGray.copy(alpha = 0.5f))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(Localization.t("Kapat", lang), fontWeight = FontWeight.Bold)
            }
        },
        containerColor = Color.White
    )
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
                        InfoRow(Localization.t("Durum", lang), statusLabel(task.status, lang))
                        InfoRow(
                            Localization.t("Atanan", lang),
                            task.assignees.filter { it.isActive }.map { it.name }
                                .takeIf { it.size > 1 }?.joinToString(", ") ?: task.assigneeName
                        )
                        if (task.deadline.isNotBlank()) InfoRow(Localization.t("Son Teslim", lang), task.deadline)
                        if (task.startedAt.isNotBlank()) InfoRow(Localization.t("Başlangıç", lang), task.startedAt)
                        if (task.completedAt.isNotBlank()) InfoRow(Localization.t("Bitiş", lang), task.completedAt)
                        if (task.note.isNotBlank()) InfoRow(Localization.t("Not", lang), task.note)
                        if (task.blockedReason.isNotBlank()) InfoRow(Localization.t("Sorun", lang), task.blockedReason)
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
    task          : Task,
    isAssigner    : Boolean,
    repo          : TasksRepository,
    workspaceId   : String,
    workspaceName : String,
    projectId     : String,
    categoryId    : String,
    lang          : String,
    currentUser   : User,
    onSnack       : (String) -> Unit,
    onDismiss     : () -> Unit,
    onLogActivity : (String, String, String) -> Unit
) {
    var blockedReason by remember { mutableStateOf(task.blockedReason) }
    var photoUrl      by remember { mutableStateOf(task.evidencePhotoUrl) }
    var isUploading   by remember { mutableStateOf(false) }
    var zoomUrl       by remember { mutableStateOf<String?>(null) }

    // Kamera / galeri tarayıcısı (fotoğraf kaydetmek için)
    val scanner = rememberCameraLauncher { imagePath ->
        if (imagePath != null) {
            isUploading = true
            repo.uploadEvidencePhoto(workspaceId, workspaceName, projectId, categoryId, task.id, task.status, imagePath, "sorunlar") { url, err ->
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
                    repo.updateTask(workspaceId, projectId, categoryId, task, updated) { _, _ -> }
                    onSnack(Localization.t("Fotoğraf yüklendi.", lang))
                } else {
                    onSnack("${Localization.t("Fotoğraf yüklenemedi:", lang)} $err")
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title            = {
            Text(
                "⚠️ ${if (isAssigner) Localization.t("Sorun Raporu", lang) else Localization.t("Sorun Bildir", lang)}",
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
                        Text(Localization.t("Bildirilen Sorun:", lang), fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
                        Text(task.blockedReason, fontSize = 14.sp)
                    } else {
                        Text(Localization.t("Henüz sorun bildirilmemiş.", lang), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (task.evidencePhotoUrl.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(Localization.t("Kanıt Fotoğrafı (Büyütmek için dokunun):", lang), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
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
                        Text(Localization.t("Yüklenen Fotoğraf (Büyütmek için dokunun):", lang), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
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
                                repo.updateTask(workspaceId, projectId, categoryId, task, updated) { ok, err ->
                                    if (!ok) onSnack("${Localization.t("Kayıt başarısız:", lang)} $err")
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
        ZoomableImageDialog(url = url, lang = lang, onDismiss = { zoomUrl = null })
    }
}

// ════════════════════════════════════════════════════════════════════════════
// AddCategoryDialog
// ════════════════════════════════════════════════════════════════════════════

@Composable
private fun AddProjectDialog(lang: String, isTaken: (String) -> Boolean, onAdd: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    val taken = isTaken(name)
    AlertDialog(
        onDismissRequest = onDismiss,
        title            = { Text(Localization.t("Proje Ekle", lang), fontWeight = FontWeight.Bold) },
        text             = {
            OutlinedTextField(
                value         = name,
                onValueChange = { name = it },
                label         = { Text(Localization.t("Proje Adı", lang)) },
                isError       = taken,
                supportingText = if (taken) {
                    { Text(Localization.t("Bu isimde bir proje zaten var.", lang)) }
                } else null,
                singleLine    = true,
                modifier      = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick  = { if (name.isNotBlank() && !taken) { onAdd(name.trim()); onDismiss() } },
                enabled  = name.isNotBlank() && !taken
            ) { Text(Localization.t("Ekle", lang)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(Localization.t("İptal", lang)) }
        }
    )
}

@Composable
private fun AddCategoryDialog(lang: String, isTaken: (String) -> Boolean, onAdd: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    val taken = isTaken(name)
    AlertDialog(
        onDismissRequest = onDismiss,
        title            = { Text(Localization.t("Kategori Ekle", lang), fontWeight = FontWeight.Bold) },
        text             = {
            OutlinedTextField(
                value         = name,
                onValueChange = { name = it },
                label         = { Text(Localization.t("Kategori Adı", lang)) },
                isError       = taken,
                supportingText = if (taken) {
                    { Text(Localization.t("Bu isimde bir kategori zaten var.", lang)) }
                } else null,
                singleLine    = true,
                modifier      = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick  = { if (name.isNotBlank() && !taken) { onAdd(name.trim()); onDismiss() } },
                enabled  = name.isNotBlank() && !taken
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
    var title          by remember { mutableStateOf("") }
    var description    by remember { mutableStateOf("") }
    var location        by remember { mutableStateOf("") }
    // "Tümü" (selectedCategoryId == "all") ya da geçersiz bir kategoriyle açılırsa ilk GERÇEK
    // kategoriye düş — aksi halde görev sahte "all" kategorisinin altına yazılıp hiçbir yerde
    // görünmezdi (bkz. aşağıdaki "Kaydet" butonunun enabled koşulu — ikinci bir güvenlik önlemi).
    var catId          by remember {
        mutableStateOf(
            if (categories.any { it.id == selectedCategoryId }) selectedCategoryId
            else categories.firstOrNull()?.id ?: ""
        )
    }
    var selectedUsers  by remember { mutableStateOf(setOf<User>()) }  // Çoklu seçim
    var priority       by remember { mutableStateOf("medium") }
    var deadline       by remember { mutableStateOf("") }
    var showDeadlinePicker by remember { mutableStateOf(false) }
    var isNumerical    by remember { mutableStateOf(false) }
    var targetStr      by remember { mutableStateOf("") }
    var unit           by remember { mutableStateOf("") }
    var assigneeSearch by remember { mutableStateOf("") }

    val assignableUsers = remember(workspaceUsers, currentUser) {
        workspaceUsers.filter {
            it.role != "boss" &&
                    it.approvedWorkspaceIds.split(",").contains(currentUser.workspaceId) &&
                    !it.email.equals(currentUser.email, ignoreCase = true) &&
                    // Kendinden YÜKSEK (veya eşit) rütbeliye görev verilemez — ör. mühendis
                    // yöneticiye/İK'ya, yönetici de İK'ya görev veremez.
                    roleLevel(it.role) < roleLevel(currentUser.role)
        }
    }
    val filteredUsers = remember(assignableUsers, assigneeSearch) {
        if (assigneeSearch.isBlank()) assignableUsers
        else assignableUsers.filter {
            "${it.name} ${it.surname}".contains(assigneeSearch, ignoreCase = true) ||
                    it.email.contains(assigneeSearch, ignoreCase = true)
        }
    }

    val priorities = listOf(
        "low" to Localization.t("Düşük", lang),
        "medium" to Localization.t("Orta", lang),
        "high" to Localization.t("Yüksek", lang),
        "urgent" to Localization.t("Acil", lang)
    )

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

                // Konum
                OutlinedTextField(
                    value         = location,
                    onValueChange = { location = it },
                    label         = { Text(Localization.t("Görev nerede yapılacak?", lang)) },
                    singleLine    = true,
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

                // Son teslim tarihi — elle yazım yerine dokunmatik takvimden seçilir
                Text(Localization.t("Son Teslim Tarihi", lang), fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp))
                        .clickable { showDeadlinePicker = true }
                        .padding(horizontal = 14.dp, vertical = 16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = deadline.ifBlank { "gg.AA.yyyy" },
                            fontSize = 15.sp,
                            color = if (deadline.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                        )
                        Text("📅", fontSize = 18.sp)
                    }
                }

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

                // Çalışan seçimi (checkbox + arama)
                Text(Localization.t("Görevi Ver", lang), fontWeight = FontWeight.SemiBold, fontSize = 12.sp)

                // Seçilen kişileri chip olarak göster
                if (selectedUsers.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(selectedUsers.toList(), key = { it.email }) { u ->
                            InputChip(
                                selected = true,
                                onClick  = { selectedUsers = selectedUsers - u },
                                label    = { Text("${u.name} ${u.surname}", fontSize = 11.sp) },
                                trailingIcon = {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = Localization.t("Çıkar", lang),
                                        modifier = Modifier.size(14.dp)
                                    )
                                },
                                shape = RoundedCornerShape(50)
                            )
                        }
                    }
                }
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
                        val isSelected = selectedUsers.any { it.email == u.email }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.1f) else Color.Transparent)
                                .clickable {
                                    selectedUsers = if (isSelected) selectedUsers.filter { it.email != u.email }.toSet()
                                    else selectedUsers + u
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${u.name} ${u.surname}",
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    fontSize   = 13.sp
                                )
                                Text(u.email, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Checkbox(
                                checked        = isSelected,
                                onCheckedChange = {
                                    selectedUsers = if (isSelected) selectedUsers.filter { it.email != u.email }.toSet()
                                    else selectedUsers + u
                                }
                            )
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
                        if (title.isBlank() || catId.isBlank() || selectedUsers.isEmpty()) return@Button
                        if (isNumerical && (targetStr.replace(',', '.').toDoubleOrNull() ?: 0.0) <= 0.0) return@Button
                        val firstUser = selectedUsers.first()
                        val assigneeList = selectedUsers.map { u ->
                            TaskAssignee(
                                email = u.email,
                                name  = "${u.name} ${u.surname}".trim(),
                                contributedValue = 0.0,
                                note  = ""
                            )
                        }
                        val task = Task(
                            // Boş bırakılır: saveTask yeni görev için Firestore'un rastgele kimliğini üretir.
                            id            = "",
                            title         = title.trim(),
                            categoryId    = catId,
                            category      = categories.firstOrNull { it.id == catId }?.name ?: "",
                            description   = description.trim(),
                            location      = location.trim(),
                            assigneeEmail = firstUser.email,
                            assigneeName  = "${firstUser.name} ${firstUser.surname}".trim(),
                            assignees     = assigneeList,
                            priority      = priority,
                            status        = "pending",
                            deadline      = deadline.trim(),
                            isNumerical   = isNumerical,
                            targetValue   = targetStr.replace(',', '.').toDoubleOrNull() ?: 0.0,
                            unit          = unit.trim(),
                            creatorEmail  = currentUser.email,
                            creatorName   = "${currentUser.name} ${currentUser.surname}".trim(),
                            creatorRole   = currentUser.role
                        )
                        onSave(task, catId)
                    },
                    enabled = title.isNotBlank() && categories.any { it.id == catId } && selectedUsers.isNotEmpty() &&
                        (!isNumerical || (targetStr.replace(',', '.').toDoubleOrNull() ?: 0.0) > 0.0)
                ) { Text(Localization.t("Kaydet", lang)) }
            }
        }
    )

    if (showDeadlinePicker) {
        val today = currentDate()
        ReceiptDatePickerDialog(
            lang = lang,
            initial = taskDeadlineToTriple(deadline) ?: today,
            minYear = today.first,
            maxYear = today.first + 5,
            onPick = { picked -> deadline = tripleToTaskDeadline(picked); showDeadlinePicker = false },
            onDismiss = { showDeadlinePicker = false }
        )
    }
}

/** Triple(yıl, ay, gün) -> "gg.AA.yyyy" */
private fun tripleToTaskDeadline(t: Triple<Int, Int, Int>): String {
    val dd = t.third.toString().padStart(2, '0')
    val mm = t.second.toString().padStart(2, '0')
    return "$dd.$mm.${t.first}"
}

/** "gg.AA.yyyy" -> Triple(yıl, ay, gün); ayrıştırılamazsa null. */
private fun taskDeadlineToTriple(s: String): Triple<Int, Int, Int>? {
    val p = s.split(".")
    if (p.size != 3) return null
    val d = p[0].toIntOrNull() ?: return null
    val m = p[1].toIntOrNull() ?: return null
    val y = p[2].toIntOrNull() ?: return null
    return Triple(y, m, d)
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
    lang: String,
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
                        contentDescription = Localization.t("Döndür", lang),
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
                        contentDescription = Localization.t("Kapat", lang),
                        tint               = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun EvidencePhotoPreview(url: String, label: String, lang: String) {
    var showZoom by remember { mutableStateOf(false) }

    Column {
        Text(
            text     = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color    = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 4.dp)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable { showZoom = true },
            contentAlignment = Alignment.Center
        ) {
            TaskNetworkImage(
                url      = url,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
            // Büyüt ikonu
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            ) {
                Text("🔍 ${Localization.t("Büyüt", lang)}", fontSize = 10.sp, color = Color.White)
            }
        }
    }

    if (showZoom) {
        ZoomableImageDialog(url = url, lang = lang, onDismiss = { showZoom = false })
    }
}

// ════════════════════════════════════════════════════════════════════════════
// RevisionNoteDialog — Yetkili revize nedeni girer
// ════════════════════════════════════════════════════════════════════════════
@Composable
private fun RevisionNoteDialog(
    taskTitle : String,
    lang      : String,
    onConfirm : (String) -> Unit,
    onDismiss : () -> Unit
) {
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("↩ ${Localization.t("Revize İste", lang)}", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text     = Localization.t("\"$taskTitle\" görevi için revize açıklaması girin:", lang),
                    fontSize = 13.sp,
                    color    = MaterialTheme.colorScheme.onSurface
                )
                OutlinedTextField(
                    value         = note,
                    onValueChange = { note = it },
                    label         = { Text(Localization.t("Ne düzeltilmeli?", lang), fontSize = 12.sp) },
                    placeholder   = { Text(Localization.t("Örn: Ölçüler yanlış, lütfen tekrar kontrol edin.", lang), fontSize = 12.sp) },
                    minLines      = 3,
                    maxLines      = 5,
                    modifier      = Modifier.fillMaxWidth(),
                    textStyle     = androidx.compose.ui.text.TextStyle(fontSize = 13.sp)
                )
            }
        },
        confirmButton = {
            Button(
                onClick  = { if (note.isNotBlank()) onConfirm(note) },
                enabled  = note.isNotBlank(),
                colors   = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828))
            ) {
                Text(Localization.t("Revize Gönder", lang), color = Color.White, fontSize = 13.sp)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(Localization.t("İptal", lang)) }
        }
    )
}

// ════════════════════════════════════════════════════════════════════════════
// RevisionFixPanel — İşçi revize notunu görür ve düzeltme gönderir
// ════════════════════════════════════════════════════════════════════════════
@Composable
private fun RevisionFixPanel(
    task          : Task,
    repo          : TasksRepository,
    workspaceId   : String,
    workspaceName : String,
    projectId     : String,
    categoryId    : String,
    lang          : String,
    onSnack       : (String) -> Unit
) {
    var fixNote      by remember(task.id) { mutableStateOf("") }
    var isUploading  by remember { mutableStateOf(false) }
    var isSending    by remember { mutableStateOf(false) }

    val revisionScanner = rememberCameraLauncher { imagePath ->
        if (imagePath != null) {
            isUploading = true
            // Eski tamamlanan fotoğrafı sil (varsa)
            if (task.evidencePhotoUrl.isNotBlank()) {
                repo.deleteEvidencePhoto(workspaceId, projectId, categoryId, task.id, "tamamlanan_görevler") { _, _ -> }
            }
            // Yeni fotoğrafı yükle
            repo.uploadEvidencePhoto(workspaceId, workspaceName, projectId, categoryId, task.id, task.status, imagePath, "tamamlanan_görevler") { url, err ->
                isUploading = false
                if (url != null) {
                    val updated = task.copy(
                        evidencePhotoUrl = url,
                        status           = "review",
                        revisionNote     = "",
                        note             = fixNote
                    )
                    repo.updateTask(workspaceId, projectId, categoryId, task, updated) { _, _ -> }
                    onSnack(Localization.t("Revize düzeltmesi gönderildi ✓", lang))
                } else {
                    onSnack("${Localization.t("Fotoğraf yüklenemedi:", lang)} $err")
                }
            }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors   = CardDefaults.cardColors(
            containerColor = Color(0xFFFFF8E1)
        ),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Yetkili notu
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("↩", fontSize = 16.sp)
                Column {
                    Text(
                        text       = Localization.t("Revize İstendi", lang),
                        fontSize   = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color      = Color(0xFFC62828)
                    )
                    if (task.revisionNote.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text     = task.revisionNote,
                            fontSize = 12.sp,
                            color    = Color(0xFF5D4037)
                        )
                    }
                }
            }

            HorizontalDivider(color = Color(0xFFFFCC02).copy(alpha = 0.5f))

            // Düzeltme notu
            OutlinedTextField(
                value         = fixNote,
                onValueChange = { fixNote = it },
                label         = { Text(Localization.t("Düzeltme Açıklaması", lang), fontSize = 11.sp) },
                placeholder   = { Text(Localization.t("Ne yaptığınızı açıklayın...", lang), fontSize = 11.sp) },
                singleLine    = true,
                modifier      = Modifier.fillMaxWidth(),
                textStyle     = androidx.compose.ui.text.TextStyle(fontSize = 13.sp)
            )

            // Fotoğraf + Gönder butonları
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // Fotoğraflı gönder
                OutlinedButton(
                    onClick  = { revisionScanner() },
                    enabled  = !isUploading && !isSending,
                    modifier = Modifier.weight(1f),
                    shape    = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(vertical = 6.dp)
                ) {
                    if (isUploading) {
                        CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                    } else {
                        Text("📸 ${Localization.t("Fotoğrafla Gönder", lang)}", fontSize = 12.sp)
                    }
                }
                // Sadece notla gönder
                Button(
                    onClick = {
                        isSending = true
                        val updated = task.copy(
                            status       = "review",
                            revisionNote = "",
                            note         = fixNote
                        )
                        repo.updateTask(workspaceId, projectId, categoryId, task, updated) { ok, _ ->
                            isSending = false
                            if (ok) onSnack(Localization.t("Düzeltme gönderildi ✓", lang))
                        }
                    },
                    enabled  = !isUploading && !isSending,
                    modifier = Modifier.weight(1f),
                    colors   = ButtonDefaults.buttonColors(containerColor = Color(0xFF1565C0)),
                    shape    = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(vertical = 6.dp)
                ) {
                    if (isSending) {
                        CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = Color.White)
                    } else {
                        Text("✓ ${Localization.t("Gönder", lang)}", fontSize = 12.sp, color = Color.White)
                    }
                }
            }
        }
    }
}

// ════════════════════════════════════════════════════════════════════════════
// ProgressFeedDialog — İlerleme günlüğü (WhatsApp tarzı mesajlaşma hattı)
// ════════════════════════════════════════════════════════════════════════════
@Composable
private fun ProgressFeedDialog(
    task: Task,
    currentUser: User,
    repo: TasksRepository,
    workspaceId: String,
    workspaceName: String,
    projectId: String,
    categoryId: String,
    workspaceUsers: List<User>,
    lang: String,
    onDismiss: () -> Unit,
    onSnack: (String) -> Unit
) {
    var messageText by remember(workspaceId, projectId, categoryId, task.id, currentUser.email) { mutableStateOf("") }
    var isSending by remember { mutableStateOf(false) }
    var isUploadingPhoto by remember { mutableStateOf(false) }

    var updates by remember { mutableStateOf<List<ProgressUpdate>>(emptyList()) }
    var isZoomedUrl by remember { mutableStateOf<String?>(null) }
    var showClearConvoConfirm by remember { mutableStateOf(false) }

    // Tamamlanan görevin konuşmasını yalnız yönetici/mühendis silebilir.
    val canClearConversation = task.status == "completed" &&
        (currentUser.role == "manager" || currentUser.role == "engineer")

    // Gerçek zamanlı güncellemeleri dinle. task.status da anahtar: görev Aktif↔Tamamlanan
    // arası taşınınca konuşma yeni konumdan (doğru koleksiyon) yeniden dinlenir.
    DisposableEffect(repo, workspaceId, projectId, categoryId, task.id, task.status, currentUser.email) {
        val dispose = repo.observeProgressUpdates(workspaceId, projectId, categoryId, task.id, task.status) { list ->
            updates = list
        }
        onDispose { dispose() }
    }

    if (showClearConvoConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConvoConfirm = false },
            title = { Text(Localization.t("Konuşmayı Sil", lang), fontWeight = FontWeight.Bold) },
            text = { Text(Localization.t("Bu görevin tüm konuşma mesajları ve fotoğrafları kalıcı olarak silinecek. Emin misiniz?", lang)) },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        showClearConvoConfirm = false
                        repo.clearTaskConversation(workspaceId, projectId, categoryId, task.id, task.status) { ok, error ->
                            if (!ok) onSnack(error ?: Localization.t("Konuşma silinemedi. Tekrar deneyin.", lang))
                        }
                    }
                ) { Text(Localization.t("Sil", lang)) }
            },
            dismissButton = {
                TextButton(onClick = { showClearConvoConfirm = false }) { Text(Localization.t("İptal", lang)) }
            }
        )
    }

    val progressScanner = rememberCameraLauncher { imagePath ->
        if (imagePath != null) {
            isSending = true
            isUploadingPhoto = true
            val pendingMessageId = repo.newMessageId(workspaceId, projectId, categoryId, task.id, task.status)
            repo.uploadProgressPhoto(workspaceId, workspaceName, projectId, categoryId, task.id, task.status, pendingMessageId, imagePath) { url, err ->
                isUploadingPhoto = false
                if (url != null) {
                    val nowTs = nowMillis()
                    val newMsg = ProgressUpdate(
                        id = pendingMessageId,
                        authorEmail = currentUser.email,
                        authorName = "${currentUser.name} ${currentUser.surname}".trim(),
                        text = "",
                        photoUrl = url,
                        timestamp = nowTs,
                        stamp = formatTimestamp(nowTs)
                    )
                    repo.addProgressUpdate(workspaceId, projectId, categoryId, task.id, task.status, newMsg, currentUser.role) { ok, error ->
                        isSending = false
                        if (!ok) onSnack(error ?: Localization.t("Fotoğraf mesajı gönderilemedi. Tekrar deneyin.", lang))
                    }
                } else {
                    isSending = false
                    onSnack(err ?: Localization.t("Fotoğraf yüklenemedi. Tekrar deneyin.", lang))
                }
            }
        }
    }

    val listState = rememberLazyListState()

    // Yeni mesaj geldiğinde en alta kaydır
    LaunchedEffect(updates.size) {
        if (updates.isNotEmpty()) {
            listState.animateScrollToItem(updates.size - 1)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = Color(0xFFECE5DD) // WhatsApp benzeri yumuşak arka plan
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Üst Başlık (Header)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = task.title,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = Localization.t("Görev Konuşması (Fotoğraf & Mesajlar)", lang),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                        )
                    }
                    // Tamamlanan görev konuşmasını silme (yalnız yönetici/mühendis).
                    if (canClearConversation && updates.isNotEmpty()) {
                        IconButton(onClick = { showClearConvoConfirm = true }) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = Localization.t("Konuşmayı Sil", lang),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = Localization.t("Kapat", lang),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                // Mesaj Akışı (Chat Feed)
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (updates.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 40.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.7f)),
                                    shape = RoundedCornerShape(20.dp)
                                ) {
                                    Text(
                                        text = Localization.t("Henüz bir mesaj veya fotoğraf gönderilmedi.", lang),
                                        fontSize = 12.sp,
                                        color = Color.DarkGray,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    } else {
                        items(updates, key = { it.id }) { msg ->
                            val isMe = msg.authorEmail.equals(currentUser.email, ignoreCase = true)
                            val bubbleColor = if (isMe) Color(0xFFE2F9C3) else Color.White
                            val alignment = if (isMe) Alignment.End else Alignment.Start

                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = alignment
                            ) {
                                Box {
                                Card(
                                    shape = RoundedCornerShape(
                                        topStart = 8.dp,
                                        topEnd = 8.dp,
                                        bottomStart = if (isMe) 8.dp else 0.dp,
                                        bottomEnd = if (isMe) 0.dp else 8.dp
                                    ),
                                    colors = CardDefaults.cardColors(containerColor = bubbleColor),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                                    modifier = Modifier.widthIn(max = 280.dp)
                                ) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        val senderUser = workspaceUsers.find { it.email.equals(msg.authorEmail, ignoreCase = true) }
                                        val roleLabel = when (senderUser?.role) {
                                            "boss" -> Localization.t("Müdür", lang)
                                            "manager" -> Localization.t("Yönetici", lang)
                                            "hr" -> Localization.t("İK", lang)
                                            "engineer" -> Localization.t("Mühendis", lang)
                                            "foreman" -> Localization.t("Formen", lang)
                                            "worker" -> Localization.t("İşçi", lang)
                                            else -> ""
                                        }
                                        val authorText = if (isMe) Localization.t("Sen", lang) else msg.authorName
                                        val authorWithRole = if (roleLabel.isNotBlank()) "$authorText ($roleLabel)" else authorText

                                        Text(
                                            text = authorWithRole,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isMe) Color(0xFF388E3C) else Color(0xFF0288D1)
                                        )

                                        if (msg.photoUrl.isNotBlank()) {
                                            Spacer(Modifier.height(4.dp))
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(160.dp)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .clickable { isZoomedUrl = msg.photoUrl }
                                            ) {
                                                TaskNetworkImage(
                                                    url = msg.photoUrl,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.BottomEnd)
                                                        .padding(4.dp)
                                                        .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                                ) {
                                                    Text("🔍 ${Localization.t("Büyüt", lang)}", fontSize = 8.sp, color = Color.White)
                                                }
                                            }
                                        }

                                        if (msg.text.isNotBlank()) {
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = msg.text,
                                                fontSize = 13.sp,
                                                color = Color.Black
                                            )
                                        }

                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = formatTimestamp(msg.timestamp),
                                            fontSize = 9.sp,
                                            color = Color.Gray,
                                            modifier = Modifier.align(Alignment.End)
                                        )
                                    }
                                }
                                }
                            }
                        }
                    }
                }

                // Fotoğraf Ekleme Önizlemesi kaldırıldı (otomatik anında gönderiliyor)

                // Mesaj/Fotoğraf Yazma Alanı (Input Bar)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.White)
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isUploadingPhoto) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp).padding(horizontal = 4.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        IconButton(
                            onClick = { progressScanner() },
                            enabled = !isSending
                        ) {
                            Text(
                                text = "📷",
                                fontSize = 20.sp
                            )
                        }
                    }

                    OutlinedTextField(
                        value = messageText,
                        onValueChange = { messageText = it },
                        placeholder = { Text(Localization.t("Mesaj yazın...", lang), fontSize = 13.sp) },
                        modifier = Modifier.weight(1f),
                        singleLine = false,
                        maxLines = 3,
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = Color.LightGray
                        )
                    )

                    TextButton(
                        onClick = {
                            val submittedDraft = messageText
                            val txt = submittedDraft.trim()
                            if (txt.isBlank()) return@TextButton

                            isSending = true
                            val nowTs = nowMillis()
                            val newMsg = ProgressUpdate(
                                id = repo.newMessageId(workspaceId, projectId, categoryId, task.id, task.status),
                                authorEmail = currentUser.email,
                                authorName = "${currentUser.name} ${currentUser.surname}".trim(),
                                text = txt,
                                photoUrl = "",
                                timestamp = nowTs,
                                stamp = formatTimestamp(nowTs)
                            )
                            repo.addProgressUpdate(workspaceId, projectId, categoryId, task.id, task.status, newMsg, currentUser.role) { ok, error ->
                                isSending = false
                                messageText = messageDraftAfterSend(messageText, submittedDraft, ok)
                                if (!ok) onSnack(error ?: Localization.t("Mesaj gönderilemedi. Tekrar deneyin.", lang))
                            }
                        },
                        enabled = messageText.isNotBlank() && !isSending && !isUploadingPhoto
                    ) {
                        if (isSending) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Text(
                                text = Localization.t("Gönder", lang),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }
        }
    }

    if (isZoomedUrl != null) {
        ZoomableImageDialog(url = isZoomedUrl!!, lang = lang, onDismiss = { isZoomedUrl = null })
    }
}

