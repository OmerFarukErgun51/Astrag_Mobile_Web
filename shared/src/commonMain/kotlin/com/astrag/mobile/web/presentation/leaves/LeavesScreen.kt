package com.astrag.mobile.web.presentation.leaves

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.domain.model.LeaveRequest

@Composable
fun LeavesScreen(user: User) {
    var leaveRequests by remember { mutableStateOf(mutableListOf(
        LeaveRequest("lv_1", user.name, user.role, "2026-07-30", "2026-07-31", "izin", "pending"),
        LeaveRequest("lv_2", user.name, user.role, "2026-08-30", "2026-08-31", "iş", "approved"),
        LeaveRequest("lv_3", user.name, user.role, "2026-07-28", "2026-07-29", "tatil", "approved"),
        LeaveRequest("lv_4", user.name, user.role, "2026-07-28", "2026-07-30", "Hasta", "approved"),
        LeaveRequest("lv_5", user.name, user.role, "2026-08-01", "2026-08-05", "Ailevi", "approved")
    )) }

    var searchQuery by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var showExcelDialog by remember { mutableStateOf(false) }

    val isAdmin = user.role == "manager" || user.role == "hr"

    // Filtrelenmiş liste tanımı (Kapsam dışı kalmaması için Column dışındadır)
    val filteredList = leaveRequests.filter { request ->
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
            onExcelClick = { showExcelDialog = true },
            onAddRequestClick = { showAddDialog = true }
        )

        // 2. ARAMA / FİLTRELEME ÇUBUĞU
        LeavesSearchBar(
            query = searchQuery,
            onQueryChange = { searchQuery = it }
        )

        // 3. İZİN GEÇMİŞİ LİSTESİ
        if (filteredList.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text("Herhangi bir kayıt bulunamadı.", color = Color.Gray, fontSize = 14.sp)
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
                        onApprove = {
                            request.status = "approved"
                            leaveRequests = leaveRequests.toMutableList()
                        },
                        onReject = {
                            request.status = "rejected"
                            leaveRequests = leaveRequests.toMutableList()
                        }
                    )
                }
            }
        }
    }

    // 4. İZİN TALEP EKLEME PENCERESİ
    if (showAddDialog) {
        LeaveRequestDialog(
            user = user,
            onDismiss = { showAddDialog = false },
            onSend = { newRequest ->
                leaveRequests.add(0, newRequest)
                showAddDialog = false
            }
        )
    }

    // 5. EXCEL SIMÜLASYONU
    if (showExcelDialog) {
        ExcelExportDialog(
            recordCount = filteredList.size,
            onDismiss = { showExcelDialog = false }
        )
    }
}