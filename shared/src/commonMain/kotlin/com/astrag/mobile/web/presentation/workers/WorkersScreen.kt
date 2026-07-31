package com.astrag.mobile.web.presentation.workers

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
import com.astrag.mobile.web.domain.model.Worker

@Composable
fun WorkersScreen(user: User) {
    // Şantiye Personeli Puantaj Veritabanı
    var workersList by remember { mutableStateOf(mutableListOf(
        Worker("wk_1", "Veli Demir", "İşçi", 1200.0, 18),
        Worker("wk_2", "Mehmet Kaya", "Formen", 1600.0, 20),
        Worker("wk_3", "Ali Yıldız", "Mühendis", 2200.0, 22),
        Worker("wk_4", "Can Yılmaz", "Kepçe Operatörü", 1500.0, 15)
    )) }

    var searchQuery by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var showExcelDialog by remember { mutableStateOf(false) }

    // Çalışan Arama / Filtreleme
    val filteredWorkers = workersList.filter { worker ->
        worker.name.contains(searchQuery, ignoreCase = true) ||
                worker.role.contains(searchQuery, ignoreCase = true)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {

        // 1. ÜST PANEL
        WorkersHeader(
            onExcelClick = { showExcelDialog = true },
            onAddWorkerClick = { showAddDialog = true }
        )

        // 2. ARAMA ÇUBUĞU
        WorkersSearchBar(
            query = searchQuery,
            onQueryChange = { searchQuery = it }
        )

        // 3. ÇALIŞAN LİSTESİ
        if (filteredWorkers.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text("Aranan kriterlere uygun çalışan bulunamadı.", color = Color.Gray, fontSize = 14.sp)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(filteredWorkers) { worker ->
                    WorkerCard(
                        worker = worker,
                        onAddYevmiye = {
                            // Yevmiye ekle (+1 Gün)
                            workersList = workersList.map {
                                if (it.id == worker.id) it.copy(workDaysCount = it.workDaysCount + 1) else it
                            }.toMutableList()
                        },
                        onPaySalary = {
                            // Maaş öde (Puantajı ve hak edişi sıfırla)
                            workersList = workersList.map {
                                if (it.id == worker.id) it.copy(workDaysCount = 0) else it
                            }.toMutableList()
                        }
                    )
                }
            }
        }
    }

    // 4. PERSONEL EKLEME PENCERESİ
    if (showAddDialog) {
        AddWorkerDialog(
            onDismiss = { showAddDialog = false },
            onSave = { newWorker ->
                workersList.add(0, newWorker)
                showAddDialog = false
            }
        )
    }

    // 5. EXCEL BİLDİRİMİ
    if (showExcelDialog) {
        WorkersExcelDialog(
            recordCount = filteredWorkers.size,
            onDismiss = { showExcelDialog = false }
        )
    }
}