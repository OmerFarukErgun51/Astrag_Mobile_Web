package com.astrag.mobile.web.presentation.tasks

import com.astrag.mobile.web.domain.roleLevel

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.domain.model.Task
import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.domain.model.ChecklistItem
import com.astrag.mobile.web.presentation.components.AppCard
import com.astrag.mobile.web.presentation.navigation.Localization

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

        TabRow(selectedTabIndex = tabIndex, modifier = Modifier.padding(vertical = 8.dp)) {
            Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }) {
                Text(Localization.t("Aktif", lang), modifier = Modifier.padding(8.dp), fontSize = 13.sp)
            }
            Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }) {
                Text(Localization.t("Sorunlar", lang), modifier = Modifier.padding(8.dp), fontSize = 13.sp)
            }
            Tab(selected = tabIndex == 2, onClick = { tabIndex = 2 }) {
                Text(Localization.t("Tamamlananlar", lang), modifier = Modifier.padding(8.dp), fontSize = 13.sp)
            }
            Tab(selected = tabIndex == 3, onClick = { tabIndex = 3 }) {
                Text(Localization.t("Dashboard", lang), modifier = Modifier.padding(8.dp), fontSize = 13.sp)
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
                Text(
                    text = task.title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .background(statusColor(task.status).copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = statusLabel(task.status),
                        fontSize = 11.sp,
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
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Sorumlu: ${task.assigneeName}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Son: ${task.deadline}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Bold
                )
            }
            
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (task.isNumerical) {
                        "İlerleme: ${task.currentValue} / ${task.targetValue} ${task.unit}"
                    } else if (task.checklist.isNotEmpty()) {
                        "Kontrol: ${task.checklist.count { it.isDone }} / ${task.checklist.size}"
                    } else {
                        "İlerleme"
                    },
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "%${task.progressPercent}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = statusColor(task.status)
                )
            }
            LinearProgressIndicator(
                progress = task.progressPercent / 100f,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp).clip(RoundedCornerShape(2.dp)),
                color = statusColor(task.status),
                trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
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

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Localization.t("Yeni Görev Oluştur", lang), fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(Localization.t("Görev Başlığı", lang)) },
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

                // Sorumlu Çalışan (En Altta)
                ExposedDropdownMenuBox(
                    expanded = dropdownExpanded,
                    onExpandedChange = { dropdownExpanded = it }
                ) {
                    OutlinedTextField(
                        value = selectedUser?.let { "${it.name} ${it.surname} (${it.role})" } ?: "",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(Localization.t("Sorumlu Çalışan", lang)) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor()
                    )
                    ExposedDropdownMenu(
                        expanded = dropdownExpanded,
                        onDismissRequest = { dropdownExpanded = false }
                    ) {
                        workspaceUsers.filter { roleLevel(it.role) < roleLevel(currentUser.role) }.forEach { u ->
                            DropdownMenuItem(
                                text = { Text("${u.name} ${u.surname} (${u.role})") },
                                onClick = {
                                    selectedUser = u
                                    dropdownExpanded = false
                                }
                            )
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
                            priority = "medium",
                            status = "pending",
                            deadline = deadline.trim(),
                            checklist = emptyList(),
                            isNumerical = isNumerical,
                            targetValue = targetVal,
                            currentValue = 0.0,
                            unit = unit.trim(),
                            creatorEmail = "",
                            creatorName = ""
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
private fun TaskDetailDialog(
    task: Task,
    currentUser: User,
    lang: String,
    onDismiss: () -> Unit,
    onUpdate: (Task) -> Unit,
    onDelete: () -> Unit,
    onUploadEvidence: (String, String, (String?) -> Unit) -> Unit
) {
    val isAssigner = currentUser.role == "manager" || currentUser.role == "engineer" || currentUser.role == "foreman"
    var showBlockDialog by remember { mutableStateOf(false) }
    var blockReason by remember { mutableStateOf("") }
    var evidenceUploading by remember { mutableStateOf(false) }

    var problemPhotoUrl by remember { mutableStateOf("") }
    var problemPhotoUploading by remember { mutableStateOf(false) }

    if (showBlockDialog) {
        AlertDialog(
            onDismissRequest = { showBlockDialog = false },
            title = { Text(Localization.t("Görev Engellendi", lang), fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = blockReason,
                        onValueChange = { blockReason = it },
                        label = { Text(Localization.t("Görevin yapılmasına engel olan durum nedir?", lang)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    if (problemPhotoUploading) {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            TextButton(onClick = {
                                problemPhotoUploading = true
                                val mockPath = "/sdcard/Download/problem_${task.id}.jpg"
                                onUploadEvidence(task.id, mockPath) { url ->
                                    problemPhotoUploading = false
                                    if (url != null) {
                                        problemPhotoUrl = url
                                    }
                                }
                            }) {
                                Icon(Icons.Default.Warning, contentDescription = "Fotoğraf Çek")
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (problemPhotoUrl.isEmpty()) "Sorun Fotoğrafı Yükle" else "Fotoğraf Değiştir")
                             }
                             if (problemPhotoUrl.isNotEmpty()) {
                                 Icon(Icons.Default.CheckCircle, contentDescription = "Yüklendi", tint = Color.Green)
                             }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        if (blockReason.isNotBlank()) {
                            onUpdate(task.copy(status = "blocked", blockedReason = blockReason.trim(), evidencePhotoUrl = problemPhotoUrl))
                            showBlockDialog = false
                        }
                    }
                ) {
                    Text(Localization.t("Bildir", lang))
                }
            },
            dismissButton = {
                TextButton(onClick = { showBlockDialog = false }) {
                    Text(Localization.t("İptal", lang))
                }
            }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(task.title, fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                Text(task.description, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(12.dp))
                
                InfoRow("Atayan", task.creatorName)
                InfoRow("Atanan", task.assigneeName)
                InfoRow("Öncelik", priorityLabel(task.priority))
                InfoRow("Teslim Tarihi", task.deadline)
                InfoRow("Durum", statusLabel(task.status))
                
                if (task.startedAt.isNotBlank()) {
                    InfoRow("Başlama Zamanı", task.startedAt)
                }
                if (task.completedAt.isNotBlank()) {
                    InfoRow("Bitirme Zamanı", task.completedAt)
                }
                if (task.status == "blocked" && task.blockedReason.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Sorun Nedeni: ${task.blockedReason}",
                        fontWeight = FontWeight.Bold,
                        color = Color.Red,
                        fontSize = 13.sp
                    )
                    if (task.evidencePhotoUrl.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Sorun Fotoğrafı:", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.Red)
                        Text("Link: ${task.evidencePhotoUrl}", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                    }
                }

                // Alt Adımlar (Checklist)
                if (task.checklist.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Yapılması Gerekenler:", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    task.checklist.forEach { item ->
                        val isWorker = !isAssigner
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = item.isDone,
                                enabled = isWorker && task.status == "in_progress",
                                onCheckedChange = { checked ->
                                    val updatedChecklist = task.checklist.map {
                                        if (it.id == item.id) it.copy(isDone = checked) else it
                                    }
                                    val doneCount = updatedChecklist.count { it.isDone }
                                    val pct = (doneCount * 100) / updatedChecklist.size
                                    onUpdate(task.copy(checklist = updatedChecklist, progressPercent = pct))
                                }
                            )
                            Text(item.text, fontSize = 13.sp, color = if (item.isDone) Color.Gray else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }

                // Sayısal İlerleme Giriş Alanı (Çalışan için)
                if (task.isNumerical) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("İlerleme Girişi (${task.unit}):", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    ) {
                        var currentValText by remember { mutableStateOf(task.currentValue.toString()) }
                        OutlinedTextField(
                            value = currentValText,
                            onValueChange = { currentValText = it },
                            placeholder = { Text("Miktar girin") },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            enabled = !isAssigner && task.status == "in_progress"
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("/ ${task.targetValue} ${task.unit}", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        if (!isAssigner && task.status == "in_progress") {
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    val enteredVal = currentValText.toDoubleOrNull() ?: 0.0
                                    val pct = if (task.targetValue > 0) ((enteredVal / task.targetValue) * 100).toInt().coerceIn(0, 100) else 0
                                    onUpdate(task.copy(currentValue = enteredVal, progressPercent = pct))
                                }
                            ) {
                                Text("Güncelle")
                            }
                        }
                    }
                }

                // Sayısal İlerleme Çubuğu
                Spacer(modifier = Modifier.height(12.dp))
                val progressLabel = if (task.isNumerical) {
                    "İlerleme: %${task.progressPercent} (${task.currentValue} / ${task.targetValue} ${task.unit})"
                } else {
                    "İlerleme: %${task.progressPercent}"
                }
                Text(progressLabel, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                LinearProgressIndicator(
                    progress = task.progressPercent / 100f,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp).clip(RoundedCornerShape(4.dp)),
                    color = statusColor(task.status)
                )

                // Kanıt Fotoğrafı Gösterimi (Tamamlanmış veya onaya sunulmuş ise)
                if (task.evidencePhotoUrl.isNotBlank() && task.status != "blocked") {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Eklenen Fotoğraf Kanıtı:", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text("Link: ${task.evidencePhotoUrl}", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                }
            }
        },
        confirmButton = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (evidenceUploading) {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                } else {
                    // Çalışan Aksiyonları
                    if (!isAssigner) {
                        if (task.status == "pending") {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        val timeNow = java.text.SimpleDateFormat("dd.MM.yyyy HH:mm").format(java.util.Date())
                                        onUpdate(task.copy(status = "in_progress", startedAt = timeNow))
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(Localization.t("İşe Başla", lang))
                                }
                                Button(
                                    onClick = { showBlockDialog = true },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                                ) {
                                    Text(Localization.t("Sorun Bildir", lang))
                                }
                            }
                        }
                        if (task.status == "in_progress") {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { showBlockDialog = true },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                                ) {
                                    Text(Localization.t("Sorun Bildir", lang))
                                }
                                Button(
                                    onClick = {
                                        val timeNow = java.text.SimpleDateFormat("dd.MM.yyyy HH:mm").format(java.util.Date())
                                        evidenceUploading = true
                                        // Cihazdaki varsayılan test dosya yolunu gönderiyoruz
                                        val mockPath = "/sdcard/Download/test_evidence_${task.id}.jpg"
                                        onUploadEvidence(task.id, mockPath) { url ->
                                            evidenceUploading = false
                                            if (url != null) {
                                                onUpdate(task.copy(status = "review", completedAt = timeNow, evidencePhotoUrl = url))
                                            } else {
                                                // Dosya yüklenemese de devam et (fall-back)
                                                onUpdate(task.copy(status = "review", completedAt = timeNow))
                                            }
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
                                ) {
                                    Text(Localization.t("İşi Bitir", lang))
                                }
                            }
                        }
                    }
                    
                    // Yönetici/Atayan Aksiyonları
                    if (isAssigner) {
                        if (task.status == "review") {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        onUpdate(task.copy(status = "in_progress"))
                                    },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                                ) {
                                    Text(Localization.t("Reddet (Geri Gönder)", lang))
                                }
                                Button(
                                    onClick = {
                                        onUpdate(task.copy(status = "completed"))
                                    },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
                                ) {
                                    Text(Localization.t("Onayla ve Arşivle", lang))
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        TextButton(onClick = onDelete, modifier = Modifier.fillMaxWidth()) {
                            Text(Localization.t("Görevi Sil", lang), color = MaterialTheme.colorScheme.error)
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
            StatCard("Toplam", total.toString(), Color(0xFF4F5D75), modifier = Modifier.weight(1f))
            StatCard("Aktif", active.toString(), Color(0xFF1E88E5), modifier = Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatCard("Sorunlu", blocked.toString(), Color(0xFFD32F2F), modifier = Modifier.weight(1f))
            StatCard("Tamamlanan", completed.toString(), Color(0xFF2E7D32), modifier = Modifier.weight(1f))
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Numerical task targets progress
        Text("Sayısal İlerleme Raporu", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Spacer(modifier = Modifier.height(8.dp))

        val numericalTasks = tasks.filter { it.isNumerical }
        if (numericalTasks.isEmpty()) {
            Text("Sayısal hedefli görev bulunmuyor.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            numericalTasks.forEach { task ->
                AppCard(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(task.title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        if (task.category.isNotBlank()) {
                            Text(task.category, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${task.currentValue} / ${task.targetValue} ${task.unit}", fontSize = 13.sp)
                            Text("%${task.progressPercent}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                        LinearProgressIndicator(
                            progress = { task.progressPercent / 100f },
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp).clip(RoundedCornerShape(2.dp)),
                            color = statusColor(task.status)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Sorunlar listesi
        Text("Sorun Bildirimleri", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.Red)
        Spacer(modifier = Modifier.height(8.dp))

        val blockedTasks = tasks.filter { it.status == "blocked" }
        if (blockedTasks.isEmpty()) {
            Text("Aktif sorunlu görev bulunmuyor.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            blockedTasks.forEach { task ->
                AppCard(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    accentColor = Color.Red
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(task.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.Red)
                        Text("Sorumlu: ${task.assigneeName}", fontSize = 12.sp)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Sorun Nedeni: ${task.blockedReason}", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        if (task.evidencePhotoUrl.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("Fotoğraf Kanıtı Link: ${task.evidencePhotoUrl}", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCard(title: String, valStr: String, color: Color, modifier: Modifier = Modifier) {
    AppCard(
        modifier = modifier,
        accentColor = color
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(title, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(4.dp))
            Text(valStr, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = color)
        }
    }
}
