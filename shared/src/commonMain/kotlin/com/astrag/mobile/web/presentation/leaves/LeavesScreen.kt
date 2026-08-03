package com.astrag.mobile.web.presentation.leaves

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
    // Reddetme sebebi penceresi için seçili talep
    var rejectingRequest by remember { mutableStateOf<LeaveRequest?>(null) }

    val isAdmin = user.role == "manager" || user.role == "hr"

    // Filtrelenmiş liste tanımı (Kapsam dışı kalmaması için Column dışındadır)
    val filteredList = requests.filter { request ->
        val matchesSearch = request.reason.contains(searchQuery, ignoreCase = true) ||
                request.workerName.contains(searchQuery, ignoreCase = true)
        val matchesRole = isAdmin || request.workerName == user.name
        matchesSearch && matchesRole
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // 1. ÜST BAŞLIK ALANI (Excel İndirme ve Ekleme Tuşları)
        LeavesHeader(
            isAdmin = isAdmin,
            lang = lang,
            onExcelClick = { showExcelDialog = true },
            onAddRequestClick = { showAddDialog = true }
        )

        // 2. ARAMA / FİLTRELEME ÇUBUĞU
        LeavesSearchBar(
            query = searchQuery,
            lang = lang,
            onQueryChange = { searchQuery = it }
        )

        // 3. İZİN GEÇMİŞİ LİSTESİ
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
                        isAdmin = isAdmin,
                        lang = lang,
                        onApprove = { onApprove(request) },
                        onReject = { rejectingRequest = request } // sebep penceresini aç
                    )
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

    // 6. EXCEL SIMÜLASYONU
    if (showExcelDialog) {
        ExcelExportDialog(
            recordCount = filteredList.size,
            lang = lang,
            onDismiss = { showExcelDialog = false }
        )
    }
}
