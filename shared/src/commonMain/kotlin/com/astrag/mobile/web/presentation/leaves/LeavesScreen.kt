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
    var searchQuery by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var showExcelDialog by remember { mutableStateOf(false) }
    var exportMessage by remember { mutableStateOf<String?>(null) }
    // Reddetme sebebi penceresi için seçili talep
    var rejectingRequest by remember { mutableStateOf<LeaveRequest?>(null) }
    // Düzenlenen izin talebi
    var editingLeaveRequest by remember { mutableStateOf<LeaveRequest?>(null) }
    // Liste / Takvim görünümü (yalnız yetkili roller takvimi görebilir)
    var calendarView by remember { mutableStateOf(false) }
    // Aktif izni varken talep açmaya çalışınca uyarı
    var activeLeaveWarning by remember { mutableStateOf(false) }

    val today = remember { currentDate() }
    val todayStr = remember { dateKey(today.first, today.second, today.third) }

    // Excel dışa aktarma yalnızca yönetici / İK / mühendiste görünür
    val canExport = user.role == "manager" || user.role == "hr" || user.role == "engineer"
    // Takvimi ve ekip izinlerini görebilen roller (yönetici / İK / mühendis)
    val showCalendarToggle = canSeeLeaveCalendar(user.role)

    // Platforma özel dışa aktarıcı (Aç = görüntüle, İndir = İndirilenler klasörü)
    val exporter = rememberLeaveExporter { _, message -> if (message.isNotBlank()) exportMessage = message }

    // Sahiplik E-POSTA ile belirlenir (ad tekil değil — aynı adlı kişiler karışmasın).
    // Eski kayıtlarda (workerEmail boş) ada düşer.
    val isMine: (LeaveRequest) -> Boolean = { r ->
        if (r.workerEmail.isNotBlank()) r.workerEmail.equals(user.email, ignoreCase = true)
        else r.workerName == user.name
    }

    // Rol bazlı görünürlük (kesin matris): işçi/formen sadece kendi; mühendis kendi+işçi+formen;
    // İK kendi+mühendis+formen+işçi; yönetici TÜM kullanıcılar.
    val visibleRequests = remember(requests, user.role, user.email, user.name) {
        requests.filter { request ->
            canSeeLeaveOf(user.role, request.role, isOwn = isMine(request))
        }
    }
    // Arama filtresi (Kapsam dışı kalmaması için Column dışındadır)
    val filteredList = remember(visibleRequests, searchQuery) {
        visibleRequests.filter { request ->
            request.reason.contains(searchQuery, ignoreCase = true) ||
                    request.workerName.contains(searchQuery, ignoreCase = true)
        }
    }
    // Kendi izinleri ile yönettiği ekip izinleri AYRI gösterilir (aynı yerde olmasın).
    // Yönetici izin talebi açmaz → "Benim İzinlerim" bölümü HİÇ gösterilmez; her şey ekip listesinde.
    val showMySection = user.role != "manager"
    val myRequests = remember(filteredList, showMySection, user.email, user.name) {
        if (showMySection) filteredList.filter { isMine(it) } else emptyList()
    }
    val teamRequests = remember(filteredList, showMySection, user.email, user.name) {
        if (showMySection) filteredList.filter { !isMine(it) } else filteredList
    }
    // Takvim yalnızca EKİP izinlerini gösterir (kendi izni çakışma görünümünü kirletmesin).
    val teamCalendar = remember(visibleRequests, user.email, user.name) {
        visibleRequests.filter { !isMine(it) }
    }

    val hasActiveLeave = remember(requests, user.email, user.name, todayStr) {
        requests.any {
            isMine(it) &&
                    (it.status == "pending" || it.status == "approved") &&
                    it.endDate >= todayStr
        }
    }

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
            onExcelClick = { showExcelDialog = true },
            onAddRequestClick = {
                if (hasActiveLeave) activeLeaveWarning = true else showAddDialog = true
            }
        )

        // 2. LİSTE / TAKVİM GEÇİŞİ (yalnız yönetici / İK / mühendis)
        if (showCalendarToggle) {
            LeavesViewToggle(
                calendarView = calendarView,
                lang = lang,
                onChange = { calendarView = it }
            )
        }

        if (calendarView) {
            // 3a. TAKVİM GÖRÜNÜMÜ — ekip izinleri (yalnız yetkili görür)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                LeaveCalendar(requests = teamCalendar, lang = lang)
            }
        } else {
            // 3b. ARAMA + İZİN GEÇMİŞİ LİSTESİ
            LeavesSearchBar(
                query = searchQuery,
                lang = lang,
                onQueryChange = { searchQuery = it }
            )

            if (filteredList.isEmpty()) {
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
                        if (myRequests.isNotEmpty()) {
                            item { LeaveSectionHeader(if (lang == "en") "My Leaves" else "Benim İzinlerim") }
                            items(myRequests, key = { it.id }) { request ->
                                LeaveListCard(request, user.role, isOwn = true, lang,
                                    onApprove = { onApprove(request) },
                                    onReject = { rejectingRequest = request },
                                    onEdit = if (request.endDate >= todayStr) { { editingLeaveRequest = request } } else null)
                            }
                        }
                        // Çalışanların İzinleri — onaylanan ve reddedilen AYRI gruplarda.
                        val teamPending = teamRequests.filter { it.status == "pending" }
                        val teamApproved = teamRequests.filter { it.status == "approved" }
                        val teamRejected = teamRequests.filter { it.status == "rejected" }
                        if (teamRequests.isNotEmpty()) {
                            item { LeaveSectionHeader(if (lang == "en") "Employees' Leaves" else "Çalışanların İzinleri") }
                        }
                        if (teamPending.isNotEmpty()) {
                            item { LeaveSubHeader(if (lang == "en") "Pending" else "Onay Bekleyenler") }
                            items(teamPending, key = { it.id }) { request ->
                                LeaveListCard(request, user.role, isOwn = false, lang,
                                    onApprove = { onApprove(request) },
                                    onReject = { rejectingRequest = request })
                            }
                        }
                        if (teamApproved.isNotEmpty()) {
                            item { LeaveSubHeader(if (lang == "en") "Approved" else "Onaylananlar") }
                            items(teamApproved, key = { it.id }) { request ->
                                LeaveListCard(request, user.role, isOwn = false, lang,
                                    onApprove = { onApprove(request) },
                                    onReject = { rejectingRequest = request })
                            }
                        }
                        if (teamRejected.isNotEmpty()) {
                            item { LeaveSubHeader(if (lang == "en") "Rejected" else "Reddedilenler") }
                            items(teamRejected, key = { it.id }) { request ->
                                LeaveListCard(request, user.role, isOwn = false, lang,
                                    onApprove = { onApprove(request) },
                                    onReject = { rejectingRequest = request })
                            }
                        }
                    } else {
                        // İşçi/formen: sadece kendi izinleri, bölüm başlığı olmadan.
                        items(filteredList, key = { it.id }) { request ->
                            LeaveListCard(request, user.role, isOwn = true, lang,
                                onApprove = { onApprove(request) },
                                onReject = { rejectingRequest = request },
                                onEdit = if (request.endDate >= todayStr) { { editingLeaveRequest = request } } else null)
                        }
                    }
                }
            }
        }
    }

    // 4. İZİN TALEP EKLEME PENCERESİ
    if (showAddDialog) {
        LeaveRequestDialog(
            user = user,
            lang = lang,
            onDismiss = { showAddDialog = false },
            onSend = { newRequest ->
                onSubmit(newRequest)
                showAddDialog = false
            }
        )
    }

    // 4b. İZİN DÜZENLEME PENCERESİ
    editingLeaveRequest?.let { target ->
        LeaveEditDialog(
            request = target,
            lang = lang,
            todayStr = todayStr,
            onDismiss = { editingLeaveRequest = null },
            onConfirm = { startDate, endDate, totalDays ->
                onUpdate(target.copy(startDate = startDate, endDate = endDate, totalDays = totalDays), target.totalDays)
                editingLeaveRequest = null
            }
        )
    }

    // 5. REDDETME SEBEBİ PENCERESİ
    rejectingRequest?.let { target ->
        RejectReasonDialog(
            workerName = target.workerName,
            lang = lang,
            onConfirm = { reason ->
                onReject(target, reason)
                rejectingRequest = null
            },
            onDismiss = { rejectingRequest = null }
        )
    }

    // 6. EXCEL DIŞA AKTAR — kapsam role göre (fişlerdeki mantık gibi):
    //    Yönetici: tümü / işçi+formen / sadece mühendis. Mühendis: sadece işçi+formen.
    fun exportFor(scope: LeaveExportScope): List<LeaveRequest> {
        val roles = leaveExportRoles(user.role, scope)
        // Excel'e YALNIZCA onaylanan izinler girer; reddedilenler sadece uygulamada görünür.
        return visibleRequests.filter { it.role in roles && it.status == "approved" }
            .sortedWith(compareBy({ it.workerName }, { it.startDate }))
    }
    if (showExcelDialog) {
        ExcelExportDialog(
            lang = lang,
            userRole = user.role,
            onOpen = { scope -> exporter.open(exportFor(scope)); showExcelDialog = false },
            onDownload = { scope -> exporter.download(exportFor(scope)); showExcelDialog = false },
            onDismiss = { showExcelDialog = false }
        )
    }

    // 8. AKTİF İZİN UYARISI — mevcut izin bitmeden yeni talep açılamaz
    if (activeLeaveWarning) {
        AlertDialog(
            onDismissRequest = { activeLeaveWarning = false },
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
                Button(onClick = { activeLeaveWarning = false }) {
                    Text(Localization.t("Tamam", lang))
                }
            },
            containerColor = Color.White
        )
    }

    // 7. DIŞA AKTARMA SONUCU BİLDİRİMİ
    exportMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { exportMessage = null },
            title = {
                Text(Localization.t("Dışa Aktar", lang), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.Black)
            },
            text = { Text(msg, fontSize = 13.sp, color = Color(0xFF555555)) },
            confirmButton = {
                Button(onClick = { exportMessage = null }) {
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
    onEdit: (() -> Unit)? = null
) {
    LeaveHistoryCard(
        request = request,
        isAdmin = if (isOwn) false else canApproveLeaveOf(viewerRole, request.role),
        lang = lang,
        onApprove = onApprove,
        onReject = onReject,
        canOverride = if (isOwn) false else canOverrideApproval(viewerRole, request.decidedByRole),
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
