package com.astrag.mobile.web.presentation.tasks

import com.astrag.mobile.web.domain.roleLevel
import com.astrag.mobile.web.domain.roleDisplayName

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.domain.model.Task
import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.domain.model.ChecklistItem
import com.astrag.mobile.web.presentation.components.AppCard
import com.astrag.mobile.web.presentation.navigation.Localization
import com.astrag.mobile.web.presentation.receipts.loadReceiptImage

private fun priorityLabel(priority: String): String = when (priority) {
    "urgent" -> "Acil"
    "high" -> "Yüksek"
    "medium" -> "Orta"
    "low" -> "Düşük"
    else -> "Orta"
}

private fun priorityColor(priority: String): Color = when (priority) {
    "urgent" -> Color(0xFFD32F2F)
    "high" -> Color(0xFFE65100)
    "medium" -> Color(0xFFFBC02D)
    "low" -> Color(0xFF1976D2)
    else -> Color(0xFF78909C)
}

private fun statusLabel(status: String): String = when (status) {
    "pending" -> "Beklemede"
    "in_progress" -> "Devam Ediyor"
    "blocked" -> "Sorun Var (Engellendi)"
    "review" -> "Onay Bekliyor"
    "completed" -> "Tamamlandı"
    else -> "Beklemede"
}

private fun statusColor(status: String): Color = when (status) {
    "pending" -> Color(0xFF78909C)
    "in_progress" -> Color(0xFF1E88E5)
    "blocked" -> Color(0xFFD32F2F)
    "review" -> Color(0xFFFF9800)
    "completed" -> Color(0xFF2E7D32)
    else -> Color(0xFF90A4AE)
}

/**
 * TUTARLI ilerleme yüzdesi (tek kaynak):
 *  - Sayısal görev → mevcut/hedef.
 *  - Kontrol listesi varsa → işaretli/toplam.
 *  - Diğer → duruma göre (tamam/onay=100, devam=50, aksi 0).
 */
private fun effectiveProgress(t: Task): Int = when {
    t.isNumerical && t.targetValue > 0 -> ((t.currentValue / t.targetValue) * 100).toInt().coerceIn(0, 100)
    t.checklist.isNotEmpty() -> ((t.checklist.count { it.isDone }.toFloat() / t.checklist.size) * 100).toInt()
    t.status == "completed" || t.status == "review" -> 100
    t.status == "in_progress" -> 50
    else -> 0
}

/** deadline "dd.MM.yyyy" bugünden ÖNCEyse gecikmiştir (tamamlanmamışsa). */
private fun isOverdue(t: Task): Boolean {
    if (t.status == "completed") return false
    val p = t.deadline.trim().split(".", "/")
    if (p.size < 3) return false
    val d = p[0].toIntOrNull() ?: return false
    val m = p[1].toIntOrNull() ?: return false
    val y = p[2].toIntOrNull() ?: return false
    val (ty, tm, td) = com.astrag.mobile.web.presentation.dashboard.components.currentDate()
    val deadlineNum = y * 10000 + m * 100 + d
    val todayNum = ty * 10000 + tm * 100 + td
    return deadlineNum < todayNum
}

@Composable
fun TasksScreen(
    user: User,
    lang: String,
    tasks: List<Task>,
    workspaceUsers: List<User>,
    onSaveTask: (Task) -> Unit,
    onDeleteTask: (String) -> Unit,
    onUploadEvidence: (String, String, (String?) -> Unit) -> Unit // (taskId, localPath, callback)
) {
    val canAssign = user.role == "manager" || user.role == "engineer" || user.role == "foreman"
    val exporter = rememberTaskExporter { _, _ -> }
    
    var showCreateDialog by remember { mutableStateOf(false) }
    var selectedTaskForDetail by remember { mutableStateOf<Task?>(null) }
    var tabIndex by remember { mutableStateOf(0) }
    var selectedCategory by remember { mutableStateOf("Tümü") }
    val categories = remember(tasks) { listOf("Tümü") + tasks.map { it.category }.filter { it.isNotBlank() }.distinct() }

    val filteredTasks = remember(tasks, tabIndex, user, selectedCategory) {
        val base = if (user.role == "manager" || user.role == "engineer" || user.role == "foreman") {
            tasks
        } else {
            tasks.filter { it.assigneeEmail.equals(user.email, ignoreCase = true) }
        }
        val catFiltered = if (selectedCategory == "Tümü") {
            base
        } else {
            base.filter { it.category.equals(selectedCategory, ignoreCase = true) }
        }
        when (tabIndex) {
            0 -> catFiltered.filter { it.status != "completed" && it.status != "blocked" }
            1 -> catFiltered.filter { it.status == "blocked" }
            2 -> catFiltered.filter { it.status == "completed" }
            else -> catFiltered
        }
    }

    if (showCreateDialog) {
        CreateTaskDialog(
            workspaceUsers = workspaceUsers,
            currentUser = user,
            lang = lang,
            onDismiss = { showCreateDialog = false },
            onSave = { onSaveTask(it) }
        )
    }

    if (selectedTaskForDetail != null) {
        // En son veritabanı durumunu yansıtmak için güncel listeyle eşleştir
        val currentTask = tasks.find { it.id == selectedTaskForDetail!!.id } ?: selectedTaskForDetail!!
        TaskDetailDialog(
            task = currentTask,
            currentUser = user,
            lang = lang,
            onDismiss = { selectedTaskForDetail = null },
            onUpdate = { updated ->
                onSaveTask(updated)
                // Detay ekranındaki referansı güncelle
                selectedTaskForDetail = updated
            },
            onDelete = {
                onDeleteTask(selectedTaskForDetail!!.id)
                selectedTaskForDetail = null
            },
            onUploadEvidence = onUploadEvidence
        )
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = Localization.t("Görevlendirmeler", lang),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(
                    onClick = { exporter.download(filteredTasks) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32)),
                    shape = RoundedCornerShape(6.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.height(36.dp)
                ) {
                    Icon(Icons.Default.Share, contentDescription = "Excel", modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Excel", fontSize = 11.sp)
                }
                if (canAssign) {
                    Button(
                        onClick = { showCreateDialog = true },
                        shape = RoundedCornerShape(6.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.height(36.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add", modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(Localization.t("Görev Ver", lang), fontSize = 11.sp)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Surface(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val tabs = listOf(
                    Triple(0, "📋", "Aktif"),
                    Triple(1, "⚠️", "Sorunlar"),
                    Triple(2, "✅", "Tamamlanan"),
                    Triple(3, "📊", "Dashboard")
                )
                tabs.forEach { (index, emoji, label) ->
                    val isSelected = tabIndex == index
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent
                            )
                            .clickable { tabIndex = index }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(emoji, fontSize = 13.sp)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = Localization.t(label, lang),
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Kategori Filtresi Chips (TabRow'un altında yer alacak)
        if (categories.size > 1) {
            ScrollableTabRow(
                selectedTabIndex = categories.indexOf(selectedCategory).coerceAtLeast(0),
                edgePadding = 0.dp,
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                containerColor = Color.Transparent,
                divider = {}
            ) {
                categories.forEach { cat ->
                    val isSelected = selectedCategory == cat
                    Tab(
                        selected = isSelected,
                        onClick = { selectedCategory = cat }
                    ) {
                        Text(
                            text = cat,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 12.dp),
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }

        if (tabIndex == 3) {
            TasksDashboard(tasks = filteredTasks, lang = lang)
        } else {
            if (filteredTasks.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text(Localization.t("Görev bulunamadı.", lang), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(filteredTasks, key = { it.id }) { task ->
                        TaskCard(task = task, lang = lang, onClick = { selectedTaskForDetail = task })
                    }
                }
            }
        }
    }
}

@Composable
private fun TaskCard(task: Task, lang: String, onClick: () -> Unit) {
    AppCard(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        accentColor = priorityColor(task.priority)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (task.category.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = task.category,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .background(statusColor(task.status).copy(alpha = 0.12f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = statusLabel(task.status),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = statusColor(task.status)
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = task.description,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2
            )
            Spacer(modifier = Modifier.height(12.dp))
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Sorumlu Kişi Avatarı ve İsmi
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val firstLetter = task.assigneeName.firstOrNull()?.toString()?.uppercase() ?: "?"
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = firstLetter,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = task.assigneeName,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                
                // Teslim Tarihi
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val overdue = isOverdue(task)
                    Text(if (overdue) "⚠️" else "📅", fontSize = 12.sp)
                    Text(
                        text = if (overdue) "${task.deadline} (Gecikti)" else task.deadline,
                        fontSize = 12.sp,
                        // Yalnız GECİKMİŞSE kırmızı; değilse nötr.
                        color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(10.dp))
            
            // İlerleme Alanı
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (task.isNumerical) {
                        "📊 Miktar: ${task.currentValue} / ${task.targetValue} ${task.unit}"
                    } else {
                        "📈 İlerleme"
                    },
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "%${effectiveProgress(task)}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = statusColor(task.status)
                )
            }
            LinearProgressIndicator(
                progress = effectiveProgress(task) / 100f,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp).clip(RoundedCornerShape(3.dp)),
                color = statusColor(task.status),
                trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateTaskDialog(
    workspaceUsers: List<User>,
    currentUser: User,
    lang: String,
    onDismiss: () -> Unit,
    onSave: (Task) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var deadline by remember { mutableStateOf("") }
    var selectedUser by remember { mutableStateOf<User?>(null) }
    var dropdownExpanded by remember { mutableStateOf(false) }

    var isNumerical by remember { mutableStateOf(false) }
    var targetValueText by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("") }
    var selectedPriority by remember { mutableStateOf("medium") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Localization.t("Yeni Görev Oluştur", lang), fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(Localization.t("Görev", lang)) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text(Localization.t("Görev Kategorisi", lang)) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(Localization.t("Açıklama / Talimat", lang)) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = deadline,
                    onValueChange = { deadline = it },
                    label = { Text(Localization.t("Teslim Tarihi (Örn: 15.08.2026)", lang)) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))

                // ÖNCELİK SEÇİMİ (artık gerçekten seçilebiliyor)
                Text(Localization.t("Öncelik", lang), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("low", "medium", "high", "urgent").forEach { p ->
                        val sel = selectedPriority == p
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (sel) priorityColor(p).copy(alpha = 0.2f) else MaterialTheme.colorScheme.surface)
                                .border(1.dp, if (sel) priorityColor(p) else MaterialTheme.colorScheme.outline, RoundedCornerShape(6.dp))
                                .clickable { selectedPriority = p }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = priorityLabel(p),
                                fontSize = 11.sp,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                                color = priorityColor(p),
                                maxLines = 1
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))

                // Sayısal Hedef Ayarları
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = isNumerical,
                        onCheckedChange = { isNumerical = it }
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(Localization.t("Sayısal Hedefli Görev", lang), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                if (isNumerical) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = targetValueText,
                            onValueChange = { targetValueText = it },
                            label = { Text(Localization.t("Hedef Miktar", lang)) },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = unit,
                            onValueChange = { unit = it },
                            label = { Text(Localization.t("Birim (Örn: mt, m²)", lang)) },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))

                // Sorumlu Çalışan — şantiyendeki (kendinden düşük rütbeli) çalışanlar; İSİMLE ara + scroll'la seç.
                Text(Localization.t("Sorumlu Çalışan", lang), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(4.dp))
                var workerSearch by remember { mutableStateOf("") }
                OutlinedTextField(
                    value = workerSearch,
                    onValueChange = { workerSearch = it },
                    label = { Text(Localization.t("İsimle ara…", lang)) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                val candidates = workspaceUsers.filter {
                    roleLevel(it.role) < roleLevel(currentUser.role) &&
                        (workerSearch.isBlank() || "${it.name} ${it.surname}".contains(workerSearch, ignoreCase = true))
                }
                if (candidates.isEmpty()) {
                    Text(
                        text = Localization.t("Çalışan bulunamadı.", lang),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(8.dp)
                    )
                } else {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        candidates.forEach { u ->
                            val sel = selectedUser?.email == u.email
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (sel) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f) else Color.Transparent)
                                    .clickable { selectedUser = u }
                                    .padding(vertical = 8.dp, horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (sel) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                }
                                Text("${u.name} ${u.surname}", fontSize = 13.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal)
                                Spacer(modifier = Modifier.weight(1f))
                                Text(roleDisplayName(u.role), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isNotBlank() && selectedUser != null) {
                        val targetVal = targetValueText.toDoubleOrNull() ?: 0.0
                        val task = Task(
                            id = "task_${System.currentTimeMillis()}",
                            title = title.trim(),
                            category = category.trim(),
                            description = description.trim(),
                            assigneeEmail = selectedUser!!.email,
                            assigneeName = "${selectedUser!!.name} ${selectedUser!!.surname}".trim(),
                            priority = selectedPriority,
                            status = "pending",
                            deadline = deadline.trim(),
                            checklist = emptyList(),
                            isNumerical = isNumerical,
                            targetValue = targetVal,
                            currentValue = 0.0,
                            unit = unit.trim(),
                            creatorEmail = currentUser.email,
                            creatorName = "${currentUser.name} ${currentUser.surname}".trim()
                        )
                        onSave(task)
                        onDismiss()
                    }
                },
                enabled = title.isNotBlank() && selectedUser != null
            ) {
                Text(Localization.t("Kaydet", lang))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(Localization.t("İptal", lang))
            }
        }
    )
}

@Composable
fun TaskDetailDialog(
    task: Task,
    currentUser: User,
    lang: String,
    onDismiss: () -> Unit,
    onUpdate: (Task) -> Unit,
    onDelete: () -> Unit,
    onUploadEvidence: (String, String, (String?) -> Unit) -> Unit
) {
    val isAssigner = currentUser.role == "manager" || currentUser.role == "engineer" || currentUser.role == "foreman"
    
    var selectedStatus by remember { mutableStateOf(task.status) }
    var enteredValue by remember { mutableStateOf(task.currentValue.toString()) }
    var enteredNote by remember { mutableStateOf(task.note.ifBlank { "" }) }
    var photoUrl by remember { mutableStateOf(task.evidencePhotoUrl) }
    var isUploading by remember { mutableStateOf(false) }

    var expandedStatus by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(Localization.t("Görev Detayı ve Güncellemeler", lang), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close")
                }
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                // Task Title in Orange/Primary
                Text(
                    text = task.title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = Color(0xFFE65100) // Beautiful orange color
                )
                if (task.category.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = task.category,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                // Task Description
                Text(
                    text = task.description,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))

                // Badges Row: ÖNCELİK: HIGH | DURUM: YAPILACAK
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Priority Badge
                    Box(
                        modifier = Modifier
                            .background(priorityColor(task.priority).copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "ÖNCELİK: ${priorityLabel(task.priority).uppercase()}",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = priorityColor(task.priority)
                        )
                    }
                    // Status Badge
                    Box(
                        modifier = Modifier
                            .background(statusColor(task.status).copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "DURUM: ${statusLabel(task.status).uppercase()}",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = statusColor(task.status)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Tarih: ${task.deadline} | Atanan: ${task.assigneeName}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(12.dp))

                // Section 1: Görev Geçmişi & Güncellemeler
                Text(
                    text = "🛠 Görev Geçmişi & Güncellemeler",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = Color(0xFFE65100)
                )
                Spacer(modifier = Modifier.height(4.dp))

                val hasHistory = task.currentValue > 0 || task.note.isNotBlank() || task.blockedReason.isNotBlank() || task.evidencePhotoUrl.isNotBlank()
                if (!hasHistory) {
                    Text(
                        text = "Henüz bir ilerleme veya fotoğraf bildirilmemiş.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (task.isNumerical) {
                            Text("Mevcut İlerleme: ${task.currentValue} / ${task.targetValue} ${task.unit} (%${effectiveProgress(task)})", fontSize = 12.sp)
                        }
                        if (task.note.isNotBlank()) {
                            Text("Not: ${task.note}", fontSize = 12.sp)
                        }
                        if (task.blockedReason.isNotBlank()) {
                            Text("⛔ Sorun: ${task.blockedReason}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFD32F2F))
                        }
                    }
                }

                // Fotoğraf Önizleme (Image Preview)
                if (photoUrl.isNotBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = if (task.status == "blocked" || selectedStatus == "blocked") "Sorun Fotoğrafı:" else "Fotoğraf Kanıtı:",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = if (task.status == "blocked" || selectedStatus == "blocked") Color.Red else MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    
                    var imageBitmap by remember(photoUrl) { mutableStateOf<ImageBitmap?>(null) }
                    LaunchedEffect(photoUrl) {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                            val loaded = loadReceiptImage(photoUrl)
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                imageBitmap = loaded
                            }
                        }
                    }
                    
                    val img = imageBitmap
                    if (img != null) {
                        Image(
                            bitmap = img,
                            contentDescription = "Kanıt Görseli",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFFEDEDED))
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider()

                // Section 2: İlerleme / Durum Bildir (Çalışan ise)
                if (!isAssigner) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "📝 İlerleme / Durum Bildir",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = Color(0xFFE65100)
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    // Yeni Durum Selection Dropdown
                    Text("Yeni Durum", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expandedStatus = true }
                            .border(1.dp, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                            .padding(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = when (selectedStatus) {
                                    "pending" -> "Yapılacak"
                                    "in_progress" -> "Devam Ediyor"
                                    "blocked" -> "Sorun Var / Engellendi"
                                    else -> statusLabel(selectedStatus)
                                },
                                fontSize = 13.sp
                            )
                            Icon(Icons.Default.ArrowDropDown, contentDescription = "Dropdown")
                        }
                        DropdownMenu(
                            expanded = expandedStatus,
                            onDismissRequest = { expandedStatus = false },
                            modifier = Modifier.fillMaxWidth(0.8f)
                        ) {
                            DropdownMenuItem(
                                text = { Text("Yapılacak") },
                                onClick = {
                                    selectedStatus = "pending"
                                    expandedStatus = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Devam Ediyor") },
                                onClick = {
                                    selectedStatus = "in_progress"
                                    expandedStatus = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Sorun Var / Engellendi") },
                                onClick = {
                                    selectedStatus = "blocked"
                                    expandedStatus = false
                                }
                            )
                        }
                    }

                    // Sayısal İlerleme (Kaç metre attı / Kaç boru attı)
                    if (task.isNumerical) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("Yapılan Miktar (${task.unit}):", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        OutlinedTextField(
                            value = enteredValue,
                            onValueChange = { enteredValue = it },
                            placeholder = { Text("Miktar girin (Hedef: ${task.targetValue} ${task.unit})") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    }

                    // Açıklama / Not
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Açıklama / Not:", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    OutlinedTextField(
                        value = enteredNote,
                        onValueChange = { enteredNote = it },
                        placeholder = { Text("Yapılan iş hakkında kısa not yazın...") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3
                    )

                    // Fotoğraf Çek / Fotoğraf Yükle
                    Spacer(modifier = Modifier.height(12.dp))
                    if (isUploading) {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = {
                                    isUploading = true
                                    val mockPath = "/sdcard/Download/test_evidence_${task.id}.jpg"
                                    onUploadEvidence(task.id, mockPath) { url ->
                                        isUploading = false
                                        if (url != null) {
                                            photoUrl = url
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(6.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Fotoğraf Yükle", modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (photoUrl.isEmpty()) "Fotoğraf Çek / Fotoğraf Yükle" else "Fotoğraf Değiştir",
                                    fontSize = 12.sp
                                )
                            }
                            if (photoUrl.isNotEmpty()) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Yüklendi",
                                    tint = Color(0xFF2E7D32),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (isAssigner) {
                    // Yönetici Onay/Red Aksiyonları
                    if (task.status == "review") {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    onUpdate(task.copy(status = "in_progress"))
                                    onDismiss()
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                            ) {
                                Text(Localization.t("Reddet (Geri Gönder)", lang), fontSize = 12.sp)
                            }
                            Button(
                                onClick = {
                                    onUpdate(task.copy(status = "completed"))
                                    onDismiss()
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
                            ) {
                                Text(Localization.t("Onayla ve Arşivle", lang), fontSize = 12.sp)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(onClick = {
                        onDelete()
                        onDismiss()
                    }, modifier = Modifier.fillMaxWidth()) {
                        Text(Localization.t("Görevi Sil", lang), color = MaterialTheme.colorScheme.error)
                    }
                } else {
                    // Çalışan Aksiyonları: "Görev Bitti" ve "Kaydet"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // 1. Kaydet Butonu (Sarı/Mavi/Kırmızı Bildirim Gider)
                        Button(
                            onClick = {
                                val newCurrentVal = enteredValue.toDoubleOrNull() ?: 0.0
                                val pct = if (task.targetValue > 0) ((newCurrentVal / task.targetValue) * 100).toInt().coerceIn(0, 100) else 0
                                val updatedTask = task.copy(
                                    status = selectedStatus,
                                    currentValue = newCurrentVal,
                                    progressPercent = pct,
                                    note = enteredNote, // genel not
                                    blockedReason = if (selectedStatus == "blocked") enteredNote else "", // yalnız engelde
                                    evidencePhotoUrl = photoUrl
                                )
                                onUpdate(updatedTask)
                                onDismiss()
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) {
                            Text(Localization.t("Kaydet", lang), fontSize = 12.sp)
                        }

                        // 2. Görev Bitti Butonu (Yeşil Bildirim Gider)
                        Button(
                            onClick = {
                                val newCurrentVal = enteredValue.toDoubleOrNull() ?: task.targetValue
                                val timeNow = java.text.SimpleDateFormat("dd.MM.yyyy HH:mm").format(java.util.Date())
                                val updatedTask = task.copy(
                                    status = "review",
                                    currentValue = newCurrentVal,
                                    progressPercent = 100,
                                    completedAt = timeNow,
                                    note = enteredNote, // genel not
                                    blockedReason = "", // bitirilirken engel yok
                                    evidencePhotoUrl = photoUrl
                                )
                                onUpdate(updatedTask)
                                onDismiss()
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
                        ) {
                            Text(Localization.t("Görev Bitti", lang), fontSize = 12.sp)
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(Localization.t("Kapat", lang))
            }
        }
    )
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(text = "$label: ", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = value, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun TasksDashboard(
    tasks: List<Task>,
    lang: String
) {
    val total = tasks.size
    val active = tasks.count { it.status != "completed" && it.status != "blocked" }
    val blocked = tasks.count { it.status == "blocked" }
    val completed = tasks.count { it.status == "completed" }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 8.dp)
    ) {
        // Grid of 4 statistic cards
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatCard("Toplam", total.toString(), Color(0xFF4F5D75), "📋", modifier = Modifier.weight(1f))
            StatCard("Aktif", active.toString(), Color(0xFF1E88E5), "⚡", modifier = Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatCard("Sorunlu", blocked.toString(), Color(0xFFD32F2F), "⚠️", modifier = Modifier.weight(1f))
            StatCard("Tamamlanan", completed.toString(), Color(0xFF2E7D32), "✅", modifier = Modifier.weight(1f))
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Numerical task targets progress
        Text("📊 Sayısal İlerleme Raporu", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
        Spacer(modifier = Modifier.height(8.dp))

        val numericalTasks = tasks.filter { it.isNumerical }
        if (numericalTasks.isEmpty()) {
            Text("Sayısal hedefli görev bulunmuyor.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            numericalTasks.forEach { task ->
                AppCard(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(task.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                            if (task.category.isNotBlank()) {
                                Text(
                                    text = task.category,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f), RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${task.currentValue} / ${task.targetValue} ${task.unit}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("%${effectiveProgress(task)}", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = statusColor(task.status))
                        }
                        LinearProgressIndicator(
                            progress = effectiveProgress(task) / 100f,
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(3.dp)),
                            color = statusColor(task.status),
                            trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Sorunlar listesi
        Text("⚠️ Sorun Bildirimleri", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFFD32F2F))
        Spacer(modifier = Modifier.height(8.dp))

        val blockedTasks = tasks.filter { it.status == "blocked" }
        if (blockedTasks.isEmpty()) {
            Text("Aktif sorunlu görev bulunmuyor.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            blockedTasks.forEach { task ->
                AppCard(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    accentColor = Color(0xFFD32F2F)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(task.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFFD32F2F))
                            Text("Sorumlu: ${task.assigneeName}", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Sorun Nedeni: ${task.blockedReason}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        
                        if (task.evidencePhotoUrl.isNotBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            var imageBitmap by remember(task.evidencePhotoUrl) { mutableStateOf<ImageBitmap?>(null) }
                            LaunchedEffect(task.evidencePhotoUrl) {
                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                                    val loaded = loadReceiptImage(task.evidencePhotoUrl)
                                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                        imageBitmap = loaded
                                    }
                                }
                            }
                            val img = imageBitmap
                            if (img != null) {
                                Image(
                                    bitmap = img,
                                    contentDescription = "Sorun Görseli",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(120.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0xFFEDEDED))
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCard(title: String, valStr: String, color: Color, icon: String, modifier: Modifier = Modifier) {
    AppCard(
        modifier = modifier,
        accentColor = color
    ) {
        Row(
            modifier = Modifier.padding(14.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(title, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Medium)
                Spacer(modifier = Modifier.height(4.dp))
                Text(valStr, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = color)
            }
            Text(icon, fontSize = 24.sp)
        }
    }
}
