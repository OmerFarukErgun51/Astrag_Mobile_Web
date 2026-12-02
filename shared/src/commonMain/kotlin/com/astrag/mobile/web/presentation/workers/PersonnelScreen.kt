package com.astrag.mobile.web.presentation.workers

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.astrag.mobile.web.data.rememberPersonnelRepository
import com.astrag.mobile.web.domain.*
import com.astrag.mobile.web.domain.model.*
import com.astrag.mobile.web.presentation.dashboard.components.formatTimestamp
import com.astrag.mobile.web.presentation.dashboard.components.currentDate

@Composable
fun PersonnelScreen(user: User, workspaces: List<Workspace>, users: List<User>, refreshKey: Int = 0) {
    val repository = rememberPersonnelRepository()
    var employees by remember(user.email) { mutableStateOf(emptyList<Employee>()) }
    var error by remember(user.email) { mutableStateOf<String?>(null) }
    var employeesError by remember(user.email) { mutableStateOf<String?>(null) }
    var loading by remember(user.email) { mutableStateOf(true) }
    var query by remember { mutableStateOf("") }
    var showArchived by remember { mutableStateOf(false) }
    var selectedId by remember(user.email) { mutableStateOf<String?>(null) }
    var detailTab by remember(selectedId) { mutableStateOf("info") }
    var history by remember(selectedId, user.email, user.role) { mutableStateOf(emptyList<EmployeeHistoryEntry>()) }
    var historyLoading by remember(selectedId) { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Employee?>(null) }
    var creating by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var pendingArchive by remember { mutableStateOf<Employee?>(null) }
    var documents by remember(selectedId, user.email, user.role, user.approvedWorkspaceIds) { mutableStateOf(emptyList<PersonnelDocument>()) }
    var documentsLoading by remember(selectedId) { mutableStateOf(true) }
    var showUpload by remember { mutableStateOf(false) }
    var replacing by remember { mutableStateOf<PersonnelDocument?>(null) }
    var progress by remember { mutableStateOf(0f) }
    var uploadBusy by remember { mutableStateOf(false) }
    var uploadError by remember { mutableStateOf<String?>(null) }

    val editableWorkspaces = workspaces.filter { canEditPersonnel(user, it.id) }
    val selected = employees.firstOrNull { it.id == selectedId }
    val names = workspaces.associate { it.id to it.name }
    val accountNames = users.associate { it.email.lowercase() to "${it.name} ${it.surname}".trim() }

    DisposableEffect(user.email, user.role, user.isActive, user.approvedWorkspaceIds, refreshKey) {
        employees = emptyList()
        loading = true
        error = null
        employeesError = null
        val stop = repository.observeEmployees(user, {
            employees = it.filter { employee -> canReadPersonnel(user, employee) }
            loading = false
        }, { error = it; employeesError = it; loading = false })
        onDispose { stop() }
    }
    DisposableEffect(selected?.id, selected?.assignedWorkspaceIds, user.email, user.role, user.isActive, user.approvedWorkspaceIds, refreshKey, detailTab) {
        documents = emptyList()
        documentsLoading = true
        val person = selected
        val stop = if (person != null && detailTab == "documents" && canReadPersonnelDocuments(user, person)) {
            repository.observeDocuments(person.id, { documents = it; documentsLoading = false }, {
                error = it; documentsLoading = false
            })
        } else ({})
        onDispose { stop() }
    }
    DisposableEffect(selected?.id, selected?.assignedWorkspaceIds, user.email, user.role, user.isActive, user.approvedWorkspaceIds, refreshKey, detailTab) {
        history = emptyList()
        val person = selected
        historyLoading = person != null && detailTab == "history"
        val stop = if (person != null && detailTab == "history" && canReadPersonnelDocuments(user, person)) {
            repository.observeHistory(person.id, { history = it; historyLoading = false }, { error = it; historyLoading = false })
        } else ({})
        onDispose { stop() }
    }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (selectedId == null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("İşçiler", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                if (editableWorkspaces.isNotEmpty()) Button(onClick = { creating = true; error = null }) { Text("İşçi ekle") }
            }
            Text(when {
                loading -> "İşçi kayıtları yükleniyor…"
                employeesError != null -> "İşçi sayısı alınamadı"
                else -> "${employees.count { !it.archived }} aktif işçi"
            }, style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(query, { query = it }, label = { Text("Ad, meslek, işçi no veya şantiye ara") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(showArchived, { showArchived = it })
                Text("Arşivlenen işçileri göster")
            }
            (employeesError ?: error)?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (loading) CircularProgressIndicator()
            val visible = employees.filter { employee ->
                (showArchived || !employee.archived) && (query.isBlank() ||
                    ("${employee.fullName} ${employee.jobTitle} ${employee.id}".contains(query, ignoreCase = true) ||
                        employee.assignedWorkspaceIds.any { (names[it] ?: it).contains(query, ignoreCase = true) }))
            }
            val groups = groupPersonnelByWorkspace(visible, workspaces, user)
            if (!loading && visible.isEmpty() && employeesError == null && error == null) Text(
                if (user.role == "foreman") "Size atanmış işçi kaydı bulunmuyor." else "İşçi kaydı bulunmuyor."
            )
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                groups.forEach { group ->
                    item(key = "workspace:${group.workspaceId}") {
                        Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(group.name, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                Text("${group.employees.size} işçi", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                    items(group.employees, key = { "employee:${group.workspaceId}:${it.id}" }) { employee ->
                        Card(Modifier.fillMaxWidth().clickable { selectedId = employee.id; error = null }) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(employee.fullName, fontWeight = FontWeight.Bold)
                                Text(employee.jobTitle.ifBlank { "Meslek belirtilmedi" })
                                if (employee.assignedWorkspaceIds.size > 1) Text("${employee.assignedWorkspaceIds.size} şantiyede kayıtlı", style = MaterialTheme.typography.bodySmall)
                                if (user.role != "foreman") Text("Formen: ${accountNames[employee.foremanEmail] ?: employee.foremanEmail.ifBlank { "Atanmadı" }}", style = MaterialTheme.typography.bodySmall)
                                if (employee.archived) Text("Arşivde", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        } else {
            TextButton(onClick = { selectedId = null; documents = emptyList(); error = null }) { Text("← İşçi listesi") }
            if (selected == null) {
                Text(if (loading) "Yükleniyor…" else "Bu işçi kaydına artık erişiminiz yok.")
            } else {
                val employee = selected
                val canEdit = canEditPersonnel(user, employee)
                val canUpload = canUploadPersonnelDocuments(user, employee)
                val canReadFiles = canReadPersonnelDocuments(user, employee)
                Text(employee.fullName, style = MaterialTheme.typography.titleLarge)
                if (canReadFiles) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("info" to "Bilgiler", "documents" to "Belgeler", "history" to "Geçmiş").forEach { (key, title) ->
                        FilterChip(detailTab == key, onClick = { detailTab = key; error = null }, label = { Text(title) })
                    }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (detailTab == "info" || !canReadFiles) Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("İşçi no: ${employee.id}", style = MaterialTheme.typography.bodySmall)
                    Text("Şantiyeler: ${employee.assignedWorkspaceIds.joinToString(", ") { names[it] ?: it }}")
                    Text("Meslek: ${employee.jobTitle.ifBlank { "—" }}")
                    Text("Telefon: ${employee.phone.ifBlank { "—" }}")
                    Text("Doğum tarihi: ${displayPersonnelDate(employee.birthDate)}")
                    Text("İşe giriş: ${displayPersonnelDate(employee.hireDate)}")
                    Text("Formen: ${accountNames[employee.foremanEmail] ?: employee.foremanEmail.ifBlank { "Atanmadı" }}")
                    if (employee.archived) Text("Bu işçi arşivlenmiştir.", color = MaterialTheme.colorScheme.error)
                    if (canEdit) {
                        OutlinedButton(onClick = { editing = employee; error = null }, enabled = !busy) { Text("Düzenle / Ekip ata") }
                        TextButton(onClick = { pendingArchive = employee }, enabled = !busy) { Text(if (employee.archived) "Aktifleştir" else "Arşivle") }
                    }
                    if (!canEdit && canUpload) Text("Ortak işçi bilgilerini ve şantiye atamalarını değiştirmek için kayıtlı tüm şantiyelerde yönetim yetkisi gerekir.", style = MaterialTheme.typography.bodySmall)
                } else if (detailTab == "history") {
                    if (historyLoading) CircularProgressIndicator()
                    Text("Son 100 kayıt işlemi", style = MaterialTheme.typography.bodySmall)
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(history, key = { it.id }) { entry -> Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(if (entry.action == "created") "İşçi kaydı oluşturuldu" else "İşçi kaydı güncellendi", fontWeight = FontWeight.Bold)
                                Text(accountNames[entry.actorEmail] ?: entry.actorEmail)
                                if (entry.createdAt > 0) Text(formatTimestamp(entry.createdAt), style = MaterialTheme.typography.bodySmall)
                                Text("Şantiyeler: ${entry.assignedWorkspaceIds.joinToString(", ") { names[it] ?: it }}", style = MaterialTheme.typography.bodySmall)
                                if (entry.previousAssignedWorkspaceIds.isNotEmpty() && entry.previousAssignedWorkspaceIds.toSet() != entry.assignedWorkspaceIds.toSet()) Text("Önceki şantiyeler: ${entry.previousAssignedWorkspaceIds.joinToString(", ") { names[it] ?: it }}", style = MaterialTheme.typography.bodySmall)
                                Text("Formen: ${accountNames[entry.foremanEmail] ?: entry.foremanEmail.ifBlank { "Atanmadı" }}", style = MaterialTheme.typography.bodySmall)
                                Text(if (entry.archived) "Arşivde" else "Aktif", style = MaterialTheme.typography.bodySmall)
                            }
                        } }
                    }
                } else if (canReadFiles) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("PDF Belgeleri", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        if (canUpload && !employee.archived) Button(onClick = { replacing = null; uploadError = null; showUpload = true }) { Text("PDF ekle") }
                    }
                    Text("${documents.count { it.status == "ready" }} dosya · ${personnelFileSize(documents.filter { it.status == "ready" }.sumOf { it.sizeBytes })} (tüm sürümler)", style = MaterialTheme.typography.bodySmall)
                    if (documentsLoading) CircularProgressIndicator()
                    DocumentList(
                        documents = documents, canEdit = canUpload && !employee.archived, busy = busy,
                        onOpen = { document ->
                            busy = true; error = null
                            repository.openDocument(document) { _, message -> busy = false; error = message }
                        },
                        onReplace = { document -> replacing = document; uploadError = null; showUpload = true },
                        onFinish = { document ->
                            busy = true; error = null
                            repository.finishDocumentUpload(document) { _, message -> busy = false; error = message }
                        },
                        onArchive = { document ->
                            busy = true; error = null
                            repository.archiveDocument(document, !document.archived) { _, message -> busy = false; error = message }
                        }
                    )
                }
            }
        }
    }

    if (creating || editing != null) EmployeeEditorDialog(
        employee = editing ?: Employee(workspaceId = editableWorkspaces.firstOrNull { it.id == user.workspaceId }?.id ?: editableWorkspaces.firstOrNull()?.id.orEmpty()),
        workspaces = editableWorkspaces, users = users, saving = saving,
        error = error, onDismiss = { if (!saving) { creating = false; editing = null; error = null } },
        onSave = { employee ->
            error = employeeValidationError(employee, personnelDateKey(currentDate()))
            if (error == null) {
                saving = true
                repository.saveEmployee(employee) { ok, message ->
                    saving = false; error = message
                    if (ok) { creating = false; editing = null }
                }
            }
        }
    )
    pendingArchive?.let { employee ->
        AlertDialog(onDismissRequest = { pendingArchive = null }, title = { Text(if (employee.archived) "İşçiyi aktifleştir" else "İşçiyi arşivle") },
            text = { Text(if (employee.archived) "${employee.fullName} tekrar aktif olacak." else "${employee.fullName} arşive taşınacak. Belgeleri ve geçmiş kayıtları korunacak.") },
            confirmButton = { TextButton(onClick = {
                pendingArchive = null; busy = true; error = null
                repository.saveEmployee(employee.copy(archived = !employee.archived)) { _, message -> busy = false; error = message }
            }) { Text("Onayla") } }, dismissButton = { TextButton(onClick = { pendingArchive = null }) { Text("Vazgeç") } })
    }
    if (showUpload && selected != null && canUploadPersonnelDocuments(user, selected) && !selected.archived) {
        val employee = selected
        DocumentUploadDialog(replacing, uploadBusy, progress, uploadError,
            onDismiss = { if (!uploadBusy) { showUpload = false; replacing = null } },
            onUpload = { draft, pdf ->
                uploadBusy = true; progress = 0f; uploadError = null
                repository.uploadDocument(employee, draft, pdf, { progress = it }) { ok, message ->
                    uploadBusy = false; uploadError = message
                    if (ok) { showUpload = false; replacing = null }
                }
            })
    }
}

@Composable
private fun EmployeeEditorDialog(employee: Employee, workspaces: List<Workspace>, users: List<User>, saving: Boolean, error: String?, onDismiss: () -> Unit, onSave: (Employee) -> Unit) {
    var name by remember(employee.id) { mutableStateOf(employee.name) }
    var surname by remember(employee.id) { mutableStateOf(employee.surname) }
    var job by remember(employee.id) { mutableStateOf(employee.jobTitle) }
    var phone by remember(employee.id) { mutableStateOf(employee.phone) }
    var hireDate by remember(employee.id) { mutableStateOf(employee.hireDate) }
    var birthDate by remember(employee.id) { mutableStateOf(employee.birthDate) }
    var workspaceIds by remember(employee.id) { mutableStateOf(employee.assignedWorkspaceIds) }
    var foremanEmail by remember(employee.id) { mutableStateOf(employee.foremanEmail) }
    val foremen = users.filter { candidate -> workspaceIds.any { canAssignForeman(candidate, it) } }.sortedBy { it.name }
    AlertDialog(onDismissRequest = { if (!saving) onDismiss() }, title = { Text(if (employee.id.isBlank()) "İşçi ekle" else "İşçiyi düzenle") },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text("Ad *") }, singleLine = true, enabled = !saving)
            OutlinedTextField(surname, { surname = it }, label = { Text("Soyad *") }, singleLine = true, enabled = !saving)
            OutlinedTextField(job, { job = it }, label = { Text("Meslek / Görev") }, singleLine = true, enabled = !saving)
            OutlinedTextField(phone, { phone = it }, label = { Text("Telefon") }, singleLine = true, enabled = !saving)
            PersonnelDateField("Doğum tarihi", birthDate, !saving, birthDate = true) { birthDate = it }
            PersonnelDateField("İşe giriş tarihi", hireDate, !saving) { hireDate = it }
            Text("Şantiyeler *", style = MaterialTheme.typography.labelMedium)
            Text("Birden fazla şantiye seçebilirsiniz. İşçi her seçili şantiyede görünür.", style = MaterialTheme.typography.bodySmall)
            workspaces.forEach { workspace ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = workspace.id in workspaceIds, enabled = !saving, onCheckedChange = { checked ->
                        workspaceIds = if (checked) (workspaceIds + workspace.id).distinct() else workspaceIds - workspace.id
                        foremanEmail = ""
                    })
                    Text(workspace.name, modifier = Modifier.weight(1f))
                }
            }
            if (employee.id.isNotBlank()) PersonnelChoice("Formen", foremen.firstOrNull { it.email.equals(foremanEmail, true) }?.let { "${it.name} ${it.surname}" } ?: "Atanmadı",
                listOf("" to "Atanmadı") + foremen.map { it.email.lowercase() to "${it.name} ${it.surname}" }, !saving) { foremanEmail = it }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (saving) LinearProgressIndicator(Modifier.fillMaxWidth())
        } },
        confirmButton = { TextButton(enabled = !saving && workspaceIds.isNotEmpty(), onClick = { onSave(employee.copy(name = name.trim(), surname = surname.trim(), jobTitle = job.trim(), phone = phone.trim(), hireDate = hireDate, birthDate = birthDate, workspaceId = employee.workspaceId.takeIf { it in workspaceIds } ?: workspaceIds.first(), workspaceIds = workspaceIds, foremanEmail = if (employee.id.isBlank()) "" else foremanEmail)) }) { Text("Kaydet") } },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !saving) { Text("Vazgeç") } })
}

@Composable
private fun PersonnelChoice(label: String, value: String, choices: List<Pair<String, String>>, enabled: Boolean = true, onChoose: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Box {
            OutlinedButton(onClick = { expanded = true }, enabled = enabled, modifier = Modifier.fillMaxWidth()) { Text(value) }
            DropdownMenu(expanded, { expanded = false }) { choices.forEach { (key, title) ->
                DropdownMenuItem(text = { Text(title) }, onClick = { expanded = false; onChoose(key) })
            } }
        }
    }
}

@Composable
private fun DocumentUploadDialog(previous: PersonnelDocument?, busy: Boolean, progress: Float, error: String?, onDismiss: () -> Unit, onUpload: (DocumentDraft, SelectedPdf) -> Unit) {
    var title by remember { mutableStateOf(previous?.title.orEmpty()) }
    var category by remember { mutableStateOf(previous?.category ?: personnelDocumentCategories.first()) }
    var date by remember { mutableStateOf("") }
    var expires by remember { mutableStateOf("") }
    var pdf by remember { mutableStateOf<SelectedPdf?>(null) }
    var validation by remember { mutableStateOf<String?>(null) }
    val currentPdf by rememberUpdatedState(pdf)
    val currentBusy by rememberUpdatedState(busy)
    DisposableEffect(Unit) {
        onDispose { if (!currentBusy) currentPdf?.let(::discardPersonnelPdf) }
    }
    val picker = rememberPersonnelPdfPicker({ picked ->
        if (busy) discardPersonnelPdf(picked) else {
            pdf?.let(::discardPersonnelPdf)
            pdf = picked
            validation = null
        }
    }, { validation = it })
    AlertDialog(onDismissRequest = { if (!busy) onDismiss() }, title = { Text(if (previous == null) "PDF belge ekle" else "Yeni belge sürümü yükle") },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (previous != null) Text("Önceki PDF korunacak; seçtiğiniz dosya yeni sürüm olarak kaydedilecek.", style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(title, { title = it.take(160) }, label = { Text("Belge adı *") }, enabled = !busy, singleLine = true)
            PersonnelChoice("Belge türü", category, personnelDocumentCategories.map { it to it }, !busy) { category = it }
            OutlinedTextField(date, { date = it }, label = { Text("Belge tarihi (YYYY-AA-GG)") }, enabled = !busy, singleLine = true)
            OutlinedTextField(expires, { expires = it }, label = { Text("Geçerlilik sonu (YYYY-AA-GG)") }, enabled = !busy, singleLine = true)
            OutlinedButton(onClick = picker, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("PDF seç (en fazla 10 MB)") }
            pdf?.let { Text("${it.fileName} · ${personnelFileSize(it.sizeBytes)}", style = MaterialTheme.typography.bodySmall) }
            (validation ?: error)?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (busy) {
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                Text("Yükleniyor: %${(progress * 100).toInt()}")
            }
        } },
        confirmButton = { TextButton(enabled = !busy && pdf != null && title.isNotBlank(), onClick = {
            validation = when {
                date.isNotBlank() && !validPersonnelDate(date) -> "Belge tarihi geçerli değil. YYYY-AA-GG biçimini kullanın."
                expires.isNotBlank() && !validPersonnelDate(expires) -> "Geçerlilik tarihi geçerli değil."
                date.isNotBlank() && expires.isNotBlank() && expires < date -> "Geçerlilik sonu belge tarihinden önce olamaz."
                else -> null
            }
            if (validation == null) pdf?.let { onUpload(DocumentDraft(title.trim(), category, date, expires, previous?.groupId.orEmpty(), previous?.id.orEmpty()), it) }
        }) { Text("Yükle") } },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Vazgeç") } })
}

@Composable
private fun ColumnScope.DocumentList(documents: List<PersonnelDocument>, canEdit: Boolean, busy: Boolean, onOpen: (PersonnelDocument) -> Unit, onReplace: (PersonnelDocument) -> Unit, onFinish: (PersonnelDocument) -> Unit, onArchive: (PersonnelDocument) -> Unit) {
    var showArchive by remember { mutableStateOf(false) }
    var expandedGroups by remember { mutableStateOf(emptySet<String>()) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(showArchive, { showArchive = it })
        Text("Arşivlenen belge sürümlerini göster", style = MaterialTheme.typography.bodySmall)
    }
    val groups = documents.filter { showArchive || !it.archived }.groupBy { it.groupId }.toList()
    if (groups.isEmpty()) Text("Henüz PDF belge kaydı bulunmuyor.")
    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(groups, key = { it.first }) { (groupId, versions) ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(versions.first().title, fontWeight = FontWeight.Bold)
                    if (versions.size > 1) TextButton(onClick = { expandedGroups = if (groupId in expandedGroups) expandedGroups - groupId else expandedGroups + groupId }) {
                        Text(if (groupId in expandedGroups) "Eski sürümleri gizle" else "Sürüm geçmişi (${versions.size})")
                    }
                    (if (groupId in expandedGroups) versions else versions.take(1)).forEach { document ->
                        val stateLabel = when (document.status) { "ready" -> "Yüklendi"; "failed" -> "Yükleme başarısız"; else -> "Yükleme tamamlanmadı" }
                        Text("${document.category} · ${personnelFileSize(document.sizeBytes)} · $stateLabel", style = MaterialTheme.typography.bodySmall)
                        Text(document.fileName, style = MaterialTheme.typography.bodySmall)
                        Text("Yükleyen: ${document.uploadedBy}", style = MaterialTheme.typography.bodySmall)
                        if (document.createdAt > 0) Text("Yükleme zamanı: ${formatTimestamp(document.createdAt)}", style = MaterialTheme.typography.bodySmall)
                        if (document.documentDate.isNotBlank()) Text("Belge tarihi: ${document.documentDate}", style = MaterialTheme.typography.bodySmall)
                        if (document.expiresOn.isNotBlank()) Text("Geçerlilik sonu: ${document.expiresOn}", style = MaterialTheme.typography.bodySmall)
                        if (document.archived) Text("Arşivde", color = MaterialTheme.colorScheme.error)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (document.status == "ready") TextButton(onClick = { onOpen(document) }, enabled = !busy) { Text("PDF aç") }
                            if (canEdit && !document.archived) {
                                if (document.status != "ready") TextButton(onClick = { onFinish(document) }, enabled = !busy) { Text("Tamamla") }
                                TextButton(onClick = { onReplace(document) }, enabled = !busy) { Text("Yeni sürüm") }
                            }
                        }
                        if (canEdit) TextButton(onClick = { onArchive(document) }, enabled = !busy) { Text(if (document.archived) "Arşivden çıkar" else "Belgeyi arşivle") }
                        if (versions.size > 1 && groupId in expandedGroups) HorizontalDivider()
                    }
                }
            }
        }
    }
}

private fun personnelFileSize(bytes: Long): String = when {
    bytes >= 1024L * 1024 * 1024 -> "${(bytes * 100 / (1024L * 1024 * 1024)) / 100.0} GB"
    bytes >= 1024L * 1024 -> "${(bytes * 100 / (1024L * 1024)) / 100.0} MB"
    else -> "${(bytes + 1023) / 1024} KB"
}
