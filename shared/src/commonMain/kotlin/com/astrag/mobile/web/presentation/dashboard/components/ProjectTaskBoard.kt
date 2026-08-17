package com.astrag.mobile.web.presentation.dashboard.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import com.astrag.mobile.web.data.TasksRepository
import com.astrag.mobile.web.domain.model.Project
import com.astrag.mobile.web.domain.model.Task
import com.astrag.mobile.web.domain.model.TaskCategory
import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.presentation.components.DropdownSelectorButton
import com.astrag.mobile.web.presentation.navigation.Localization
import com.astrag.mobile.web.presentation.tasks.TaskCard

/**
 * Ana menüde (Dashboard) Proje -> Kategori -> Görev okuma (salt görüntüleme) hiyerarşisi.
 * Buradan HİÇBİR şey oluşturulamaz — proje/kategori/görev oluşturma Görevlendirmeler
 * (TasksScreen) sekmesinde yapılır. Kendi proje/kategori dinleyicisini kurar (gerçek iç içe
 * Firestore yapısı: GörevKategorileri/{projectId}/Kategoriler/{catId}); [tasks] çağıran
 * panelden (Manager/EngineerPanel) gelir.
 */
@Composable
fun ProjectTaskBoard(
    lang: String,
    workspaceId: String,
    tasks: List<Task>,
    currentUser: User,
    repo: TasksRepository,
    workspaceName: String,
    canAssign: Boolean,
    workspaceUsers: List<User>,
    onLogActivity: (String, String, String) -> Unit
) {
    var projectDocs by remember { mutableStateOf<List<Project>>(emptyList()) }
    DisposableEffect(workspaceId) {
        val dispose = repo.observeProjects(workspaceId) { projs -> projectDocs = projs }
        onDispose { dispose() }
    }

    if (projectDocs.isEmpty()) return

    var selectedProjectId by remember { mutableStateOf("") }
    LaunchedEffect(projectDocs) {
        if (projectDocs.none { it.id == selectedProjectId }) {
            selectedProjectId = projectDocs.firstOrNull()?.id ?: ""
        }
    }
    val selectedProjectName = remember(projectDocs, selectedProjectId) {
        projectDocs.firstOrNull { it.id == selectedProjectId }?.name ?: ""
    }

    var categories by remember { mutableStateOf<List<TaskCategory>>(emptyList()) }
    DisposableEffect(workspaceId, selectedProjectId) {
        if (selectedProjectId.isNotBlank()) {
            val dispose = repo.observeCategories(workspaceId, selectedProjectId) { cats -> categories = cats }
            onDispose { dispose() }
        } else {
            categories = emptyList()
            onDispose { }
        }
    }

    var selectedCategoryId by remember { mutableStateOf("") }
    LaunchedEffect(categories) {
        if (categories.none { it.id == selectedCategoryId }) {
            selectedCategoryId = categories.firstOrNull()?.id ?: ""
        }
    }

    var selectedTaskForDetail by remember { mutableStateOf<Task?>(null) }

    val tasksInCategory = remember(tasks, selectedCategoryId) {
        tasks.filter { it.categoryId == selectedCategoryId }
    }

    // ── Görev detay dialogu (Görevlendirmeler'deki ile birebir aynı) ────────────
    selectedTaskForDetail?.let { task ->
        val currentTask = tasks.firstOrNull { it.id == task.id } ?: task
        Dialog(
            onDismissRequest = { selectedTaskForDetail = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .fillMaxHeight(0.9f)
                    .clip(RoundedCornerShape(16.dp)),
                color = MaterialTheme.colorScheme.background
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        IconButton(onClick = { selectedTaskForDetail = null }) {
                            Icon(Icons.Default.Close, contentDescription = Localization.t("Kapat", lang))
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                    ) {
                        TaskCard(
                            task = currentTask,
                            currentUser = currentUser,
                            lang = lang,
                            repo = repo,
                            workspaceId = workspaceId,
                            workspaceName = workspaceName,
                            projectId = currentTask.projectId,
                            categoryId = currentTask.categoryId,
                            projectName = selectedProjectName,
                            canAssign = canAssign,
                            workspaceUsers = workspaceUsers,
                            onDelete = { t ->
                                repo.deleteTask(workspaceId, t.projectId, t.categoryId, t.id) { _, _ -> }
                                selectedTaskForDetail = null
                            },
                            onSnack = {},
                            onLogActivity = onLogActivity
                        )
                    }
                }
            }
        }
    }

    Column {
        Text(
            text = Localization.t("Projeler", lang),
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)
        )

        DropdownSelectorButton(
            placeholder = Localization.t("Proje Seç", lang),
            options     = projectDocs.map { it.name }.sorted(),
            selected    = selectedProjectName,
            onSelect    = { name -> selectedProjectId = projectDocs.firstOrNull { it.name == name }?.id ?: "" }
        )

        if (selectedProjectId.isNotBlank()) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .height(360.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
            ) {
                Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                    Text(
                        text = selectedProjectName,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(10.dp))

                    val selectedCategoryName = remember(categories, selectedCategoryId) {
                        categories.firstOrNull { it.id == selectedCategoryId }?.name ?: ""
                    }
                    DropdownSelectorButton(
                        placeholder = Localization.t("Kategori Seç", lang),
                        options     = categories.map { it.name },
                        selected    = selectedCategoryName,
                        onSelect    = { name ->
                            selectedCategoryId = categories.firstOrNull { it.name == name }?.id ?: ""
                        }
                    )

                    Spacer(Modifier.height(10.dp))

                    if (tasksInCategory.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = Localization.t("Bu kategoride görev yok.", lang),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(tasksInCategory, key = { it.id }) { task ->
                                ProjectBoardTaskRow(task = task, lang = lang, onClick = { selectedTaskForDetail = task })
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Durumu tek bakışta gösteren renkli nokta: yeşil=tamamlandı, sarı=devam ediyor, kırmızı=sorun. */
private fun taskStatusDotColor(status: String): Color = when (status) {
    "completed"   -> Color(0xFF4CAF50)
    "in_progress" -> Color(0xFFFFC107)
    "blocked"     -> Color(0xFFD32F2F)
    else          -> Color(0xFF9E9E9E) // beklemede/onayda — nötr
}

/** Tek satırlık görev kartı: başlık solda, durum noktası sağda. Tıklanınca tam detay dialogu açılır. */
@Composable
private fun ProjectBoardTaskRow(task: Task, lang: String, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = Localization.tContent(task.title, lang),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(taskStatusDotColor(task.status))
            )
        }
    }
}
