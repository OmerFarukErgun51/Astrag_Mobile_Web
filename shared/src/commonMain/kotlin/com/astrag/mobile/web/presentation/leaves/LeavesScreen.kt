package com.astrag.mobile.web.presentation.leaves

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.domain.model.LeaveRequest
import com.astrag.mobile.web.domain.canApproveLeaveOf
import com.astrag.mobile.web.domain.canOverrideApproval
import com.astrag.mobile.web.domain.canSeeLeaveOf
import com.astrag.mobile.web.domain.canSeeLeaveCalendar
import com.astrag.mobile.web.presentation.dashboard.components.currentDate
import com.astrag.mobile.web.presentation.navigation.Localization
import com.astrag.mobile.web.domain.*
import com.astrag.mobile.web.domain.model.Employee
import com.astrag.mobile.web.presentation.workers.*
import com.astrag.mobile.web.presentation.dashboard.components.nowMillis

@Composable
fun rememberLeavesViewModel(user: User, requests: List<LeaveRequest>, crew: List<Employee>): LeavesViewModel {
    val viewModel = remember(user) { LeavesViewModel(user) }
    LaunchedEffect(requests, crew) {
        viewModel.updateRequests(requests, crew)
    }
    return viewModel
}

@Composable
fun LeavesScreen(
    user: User,
    lang: String,
    requests: List<LeaveRequest>,
    onSubmit: (LeaveRequest) -> Unit,
    onApprove: (LeaveRequest) -> Unit,
    onReject: (LeaveRequest, String) -> Unit,
    onUpdate: (LeaveRequest, Int) -> Unit
) {
    val crew = rememberWorkerRecords(user)
    val viewModel = rememberLeavesViewModel(user, requests, crew.employees)
    var chooseWorker by remember(user.email, user.workspaceId) { mutableStateOf(false) }
    var workerId by remember(user.email, user.workspaceId) { mutableStateOf<String?>(null) }
    val state by viewModel.uiState.collectAsState()

    val today = remember { currentDate() }
    val todayStr = remember { dateKey(today.first, today.second, today.third) }

    // Excel dışa aktarma yalnızca yönetici / İK / mühendiste görünür
    val canExport = user.role == "manager" || user.role == "hr" || user.role == "engineer"
    // Takvimi ve ekip izinlerini görebilen roller (yönetici / İK / mühendis)
    val showCalendarToggle = canSeeLeaveCalendar(user.role) || user.role == "foreman"

    // Platforma özel dışa aktarıcı (Aç = görüntüle, İndir = İndirilenler klasörü)
    val exporter = rememberLeaveExporter { _, message -> if (message.isNotBlank()) viewModel.setExportMessage(message) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // 1. ÜST BAŞLIK ALANI (Excel İndirme ve Ekleme Tuşları)
        LeavesHeader(
            // Yönetici hariç herkes izin talebi açabilir (İK dahil).
            canRequestLeave = user.role != "manager",
            canExport = canExport,
            lang = lang,
            onExcelClick = { viewModel.setShowExcelDialog(true) },
            onAddRequestClick = {
                if (state.hasActiveLeave) viewModel.setActiveLeaveWarning(true) else viewModel.setShowAddDialog(true)
            }
        )
        if (user.role in setOf("foreman", "engineer", "hr")) {
            OutlinedButton(onClick = { chooseWorker = true }, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) { Text("Çalışan İzni") }
            crew.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }

        // 2. LİSTE / TAKVİM GEÇİŞİ (yalnız yönetici / İK / mühendis)
        if (showCalendarToggle) {
            LeavesViewToggle(
                calendarView = state.calendarView,
                lang = lang,
                onChange = { viewModel.setCalendarView(it) }
            )
        }

        if (state.calendarView) {
            // 3a. TAKVİM GÖRÜNÜMÜ — ekip izinleri (yalnız yetkili görür)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                LeaveCalendar(requests = state.teamCalendar, lang = lang)
            }
        } else {
            // 3b. ARAMA + İZİN GEÇMİŞİ LİSTESİ
            LeavesSearchBar(
                query = state.searchQuery,
                lang = lang,
                onQueryChange = { viewModel.updateSearchQuery(it) }
            )

            if (state.filteredList.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(Localization.t("leaves_no_record", lang), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (showCalendarToggle) {
                        // Benim İzinlerim (yalnız kendi talebi olanlar — İK/mühendis; yöneticide boş).
                        if (state.myRequests.isNotEmpty()) {
                            item { LeaveSectionHeader(if (lang == "en") "My Leaves" else "Benim İzinlerim") }
                            items(state.myRequests, key = { it.id }) { request ->
                                LeaveListCard(request, user.role, isOwn = true, lang,
                                    onApprove = { onApprove(request) },
                                    onReject = { viewModel.setRejectingRequest(request) },
                                    onEdit = if (request.endDate >= todayStr) { { viewModel.setEditingLeaveRequest(request) } } else null)
                            }
                        }
                        // Çalışanların İzinleri — onaylanan ve reddedilen AYRI gruplarda.
                        val teamPending = state.teamRequests.filter { it.status == "pending" }
                        val teamApproved = state.teamRequests.filter { it.status == "approved" }
                        val teamRejected = state.teamRequests.filter { it.status == "rejected" }
                        if (state.teamRequests.isNotEmpty()) {
                            item { LeaveSectionHeader(if (lang == "en") "Employees' Leaves" else "Çalışanların İzinleri") }
                        }
                        if (teamPending.isNotEmpty()) {
                            item { LeaveSubHeader(if (lang == "en") "Pending" else "Onay Bekleyenler") }
                            items(teamPending, key = { it.id }) { request ->
                                LeaveListCard(request, user.role, isOwn = false, lang,
                                    onApprove = { onApprove(request) },
                                    onReject = { viewModel.setRejectingRequest(request) },
                                    onEdit = if (canEditCrewLeave(user, request, crew.employees) && request.endDate >= todayStr) ({ viewModel.setEditingLeaveRequest(request) }) else null,
                                    crewDecision = canDecideCrewLeave(user, request, crew.employees))
                            }
                        }
                        if (teamApproved.isNotEmpty()) {
                            item { LeaveSubHeader(if (lang == "en") "Approved" else "Onaylananlar") }
                            items(teamApproved, key = { it.id }) { request ->
                                LeaveListCard(request, user.role, isOwn = false, lang,
                                    onApprove = { onApprove(request) },
                                    onReject = { viewModel.setRejectingRequest(request) },
                                    onEdit = if (canEditCrewLeave(user, request, crew.employees) && request.endDate >= todayStr) ({ viewModel.setEditingLeaveRequest(request) }) else null,
                                    crewDecision = canDecideCrewLeave(user, request, crew.employees))
                            }
                        }
                        if (teamRejected.isNotEmpty()) {
                            item { LeaveSubHeader(if (lang == "en") "Rejected" else "Reddedilenler") }
                            items(teamRejected, key = { it.id }) { request ->
                                LeaveListCard(request, user.role, isOwn = false, lang,
                                    onApprove = { onApprove(request) },
                                    onReject = { viewModel.setRejectingRequest(request) },
                                    crewDecision = canDecideCrewLeave(user, request, crew.employees))
                            }
                        }
                    } else {
                        // İşçi/formen: sadece kendi izinleri, bölüm başlığı olmadan.
                        items(state.filteredList, key = { it.id }) { request ->
                            LeaveListCard(request, user.role, isOwn = true, lang,
                                onApprove = { onApprove(request) },
                                onReject = { viewModel.setRejectingRequest(request) },
                                onEdit = if (request.endDate >= todayStr) { { viewModel.setEditingLeaveRequest(request) } } else null)
                        }
                    }
                }
            }
        }
    }

    if (chooseWorker) CrewEmployeePicker("İzin kaydı için işçi seçin", crew, { workerId = it.id; chooseWorker = false }, { chooseWorker = false })
    workerId?.let { id ->
        val employee = crew.employees.firstOrNull { it.id == id }
        LeaveRequestDialog(user, lang, onDismiss = { workerId = null }, employeeName = employee?.fullName ?: "İşçi",
            existingWorkerLeaves = requests.filter { it.employeeId == id },
            validationError = if (employee == null || !canRecordForEmployee(user, employee)) "İşçi ataması değişti veya kayıt arşivlendi. Ekibinizi kontrol edin." else null,
            onSend = { draft ->
                if (employee != null && canRecordForEmployee(user, employee)) {
                    onSubmit(approvedCrewLeave(user, employee, draft, nowMillis()))
                    workerId = null
                }
            })
    }

    // 4. İZİN TALEP EKLEME PENCERESİ
    if (state.showAddDialog) {
        LeaveRequestDialog(
            user = user,
            lang = lang,
            onDismiss = { viewModel.setShowAddDialog(false) },
            onSend = { newRequest ->
                onSubmit(newRequest)
                viewModel.setShowAddDialog(false)
            }
        )
    }

    // 4b. İZİN DÜZENLEME PENCERESİ
    state.editingLeaveRequest?.let { target ->
        LeaveEditDialog(
            request = target,
            lang = lang,
            todayStr = todayStr,
            onDismiss = { viewModel.setEditingLeaveRequest(null) },
            onConfirm = { startDate, endDate, totalDays ->
                onUpdate(target.copy(startDate = startDate, endDate = endDate, totalDays = totalDays), target.totalDays)
                viewModel.setEditingLeaveRequest(null)
            }
        )
    }

    // 5. REDDETME SEBEBİ PENCERESİ
    state.rejectingRequest?.let { target ->
        RejectReasonDialog(
            workerName = target.workerName,
            lang = lang,
            onConfirm = { reason ->
                onReject(target, reason)
                viewModel.setRejectingRequest(null)
            },
            onDismiss = { viewModel.setRejectingRequest(null) }
        )
    }

    // 6. EXCEL DIŞA AKTAR — kapsam role göre (fişlerdeki mantık gibi):
    //    Yönetici: tümü / işçi+formen / sadece mühendis. Mühendis: sadece işçi+formen.
    fun exportFor(scope: LeaveExportScope): List<LeaveRequest> {
        val roles = leaveExportRoles(user.role, scope)
        // Excel'e YALNIZCA onaylanan izinler girer; reddedilenler sadece uygulamada görünür.
        return state.visibleRequests.filter { it.role in roles && it.status == "approved" }
            .sortedWith(compareBy({ it.workerName }, { it.startDate }))
    }
    if (state.showExcelDialog) {
        ExcelExportDialog(
            lang = lang,
            userRole = user.role,
            onDownload = { scope -> exporter.download(exportFor(scope)); viewModel.setShowExcelDialog(false) },
            onDismiss = { viewModel.setShowExcelDialog(false) }
        )
    }

    // 8. AKTİF İZİN UYARISI — mevcut izin bitmeden yeni talep açılamaz
    if (state.activeLeaveWarning) {
        AlertDialog(
            onDismissRequest = { viewModel.setActiveLeaveWarning(false) },
            title = {
                Text(
                    if (lang == "en") "You already have leave" else "Zaten aktif iznin var",
                    fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.Black
                )
            },
            text = {
                Text(
                    if (lang == "en")
                        "You can request new leave only after your current leave has ended."
                    else
                        "Yeni izin talebini ancak mevcut iznin bitiş tarihi geçtikten sonra açabilirsin.",
                    fontSize = 13.sp, color = Color(0xFF555555)
                )
            },
            confirmButton = {
                Button(onClick = { viewModel.setActiveLeaveWarning(false) }) {
                    Text(Localization.t("Tamam", lang))
                }
            },
            containerColor = Color.White
        )
    }

    // 7. DIŞA AKTARMA SONUCU BİLDİRİMİ
    state.exportMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { viewModel.setExportMessage(null) },
            title = {
                Text(Localization.t("Dışa Aktar", lang), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.Black)
            },
            text = { Text(msg, fontSize = 13.sp, color = Color(0xFF555555)) },
            confirmButton = {
                Button(onClick = { viewModel.setExportMessage(null) }) {
                    Text(Localization.t("Tamam", lang))
                }
            },
            containerColor = Color.White
        )
    }
}

/** İzinler ekranında Liste / Takvim görünümü seçici. */
@Composable
private fun LeavesViewToggle(
    calendarView: Boolean,
    lang: String,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Button(
            onClick = { onChange(false) },
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(8.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (!calendarView) MaterialTheme.colorScheme.primary else Color(0xFF37474F)
            )
        ) {
            Text(
                if (lang == "en") "List" else "Liste",
                fontWeight = if (!calendarView) FontWeight.Bold else FontWeight.Normal
            )
        }
        Button(
            onClick = { onChange(true) },
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(8.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (calendarView) MaterialTheme.colorScheme.primary else Color(0xFF37474F)
            )
        ) {
            Text(
                if (lang == "en") "Calendar" else "Takvim",
                fontWeight = if (calendarView) FontWeight.Bold else FontWeight.Normal
            )
        }
    }
}

/** Liste bölüm başlığı ("Benim İzinlerim" / "Çalışanların İzinleri"). */
@Composable
private fun LeaveSectionHeader(title: String) {
    Text(
        text = title,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        color = Color(0xFFFFA726),
        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
    )
}

/** Durum alt başlığı ("Onay Bekleyenler" / "Onaylananlar" / "Reddedilenler"). */
@Composable
private fun LeaveSubHeader(title: String) {
    Text(
        text = title,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = Color(0xFF9E9E9E),
        modifier = Modifier.padding(top = 2.dp)
    )
}

/** Liste kartı: role göre onay/ret ve üst-onay iptali yetkisini hesaplayıp karta geçirir. */
@Composable
private fun LeaveListCard(
    request: LeaveRequest,
    viewerRole: String,
    isOwn: Boolean,
    lang: String,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    onEdit: (() -> Unit)? = null,
    crewDecision: Boolean = false
) {
    LeaveHistoryCard(
        request = request,
        isAdmin = !isOwn && (crewDecision || canApproveLeaveOf(viewerRole, request.role)),
        lang = lang,
        onApprove = onApprove,
        onReject = onReject,
        canOverride = !isOwn && (crewDecision || canOverrideApproval(viewerRole, request.decidedByRole)),
        onEdit = onEdit
    )
}

/** "YYYY-AA-GG" anahtarı (endDate ile aynı biçim; kronolojik string karşılaştırması için). */
private fun dateKey(y: Int, m: Int, d: Int): String {
    val mm = if (m < 10) "0$m" else "$m"
    val dd = if (d < 10) "0$d" else "$d"
    return "$y-$mm-$dd"
}

/** Excel kapsamına göre hangi talep sahibi rollerinin aktarılacağı (rol yetkisiyle sınırlı). */
private fun leaveExportRoles(userRole: String, scope: LeaveExportScope): Set<String> {
    val base = when (userRole) {
        "manager" -> setOf("worker", "foreman", "engineer", "hr", "manager")
        "hr" -> setOf("worker", "foreman", "engineer", "hr")
        "engineer" -> setOf("worker", "foreman", "engineer")
        else -> emptySet()
    }
    return when (scope) {
        LeaveExportScope.ALL -> base
        LeaveExportScope.WORKER_FOREMAN -> base intersect setOf("worker", "foreman")
        LeaveExportScope.ENGINEER -> base intersect setOf("engineer")
    }
}
