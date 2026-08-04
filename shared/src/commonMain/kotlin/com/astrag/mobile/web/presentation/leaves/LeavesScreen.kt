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
import com.astrag.mobile.web.domain.canManageLeaveOf
import com.astrag.mobile.web.domain.canSeeLeaveCalendar
import com.astrag.mobile.web.presentation.navigation.Localization

@Composable
fun LeavesScreen(


    user: User,
    lang: String,
    requests: List<LeaveRequest>,
    onSubmit: (LeaveRequest) -> Unit,
    onApprove: (LeaveRequest) -> Unit,
    onReject: (LeaveRequest, String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var showExcelDialog by remember { mutableStateOf(false) }
    var exportMessage by remember { mutableStateOf<String?>(null) }
    // Reddetme sebebi penceresi için seçili talep
    var rejectingRequest by remember { mutableStateOf<LeaveRequest?>(null) }
    // Liste / Takvim görünümü (yalnız yetkili roller takvimi görebilir)
    var calendarView by remember { mutableStateOf(false) }

    // Header'daki "Talep Ekle" davranışı için (yönetici/İK talep açmaz, onaylar)
    val isAdmin = user.role == "manager" || user.role == "hr"
    // Excel dışa aktarma yalnızca yönetici / İK / mühendiste görünür
    val canExport = user.role == "manager" || user.role == "hr" || user.role == "engineer"
    // Takvimi ve ekip izinlerini görebilen roller (yönetici / İK / mühendis)
    val showCalendarToggle = canSeeLeaveCalendar(user.role)

    // Platforma özel dışa aktarıcı (Aç = görüntüle, İndir = İndirilenler klasörü)
    val exporter = rememberLeaveExporter { _, message -> if (message.isNotBlank()) exportMessage = message }

    // Rol bazlı görünürlük: kendi talebi + yönetebildiği (kendinden düşük seviye) talepler.
    // İşçi/formen yalnız kendi talebini görür; mühendis işçi+formen; İK+altı; yönetici tümü.
    val visibleRequests = requests.filter { request ->
        request.workerName == user.name || canManageLeaveOf(user.role, request.role)
    }
    // Arama filtresi (Kapsam dışı kalmaması için Column dışındadır)
    val filteredList = visibleRequests.filter { request ->
        request.reason.contains(searchQuery, ignoreCase = true) ||
                request.workerName.contains(searchQuery, ignoreCase = true)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // 1. ÜST BAŞLIK ALANI (Excel İndirme ve Ekleme Tuşları)
        LeavesHeader(
            isAdmin = isAdmin,
            canExport = canExport,
            lang = lang,
            onExcelClick = { showExcelDialog = true },
            onAddRequestClick = { showAddDialog = true }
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
                LeaveCalendar(requests = visibleRequests, lang = lang)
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
                    Text(Localization.t("leaves_no_record", lang), color = Color.Gray, fontSize = 14.sp)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(filteredList) { request ->
                        LeaveHistoryCard(
                            request = request,
                            // Onay/ret yalnız yönetebildiği (kendinden düşük seviye) talepte görünür
                            isAdmin = canManageLeaveOf(user.role, request.role),
                            lang = lang,
                            onApprove = { onApprove(request) },
                            onReject = { rejectingRequest = request } // sebep penceresini aç
                        )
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

    // 6. EXCEL DIŞA AKTAR — Aç (görüntüle, klon yok) / İndir (klonlu)
    //    Tüm kişilerin izinleri aktarılır (arama filtresinden bağımsız).
    val exportData = requests.sortedWith(compareBy({ it.workerName }, { it.startDate }))
    if (showExcelDialog) {
        ExcelExportDialog(
            lang = lang,
            onOpen = { exporter.open(exportData); showExcelDialog = false },
            onDownload = { exporter.download(exportData); showExcelDialog = false },
            onDismiss = { showExcelDialog = false }
        )
    }

    // 7. DIŞA AKTARMA SONUCU BİLDİRİMİ
    exportMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { exportMessage = null },
            title = {
                Text(Localization.t("Dışa Aktar", lang), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.Black)
            },
            text = { Text(msg, fontSize = 13.sp, color = Color.DarkGray) },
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
