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
import com.astrag.mobile.web.presentation.navigation.Localization

@Composable
fun WorkersScreen(user: User, lang: String) {
    var workersList by remember { mutableStateOf(mutableListOf<Worker>()) }

    var searchQuery by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var showExcelDialog by remember { mutableStateOf(false) }

    val filteredWorkers = workersList.filter { worker ->
        worker.name.contains(searchQuery, ignoreCase = true) ||
                worker.role.contains(searchQuery, ignoreCase = true)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        WorkersHeader(
            lang = lang,
            onExcelClick = { showExcelDialog = true },
            onAddWorkerClick = { showAddDialog = true }
        )

        WorkersSearchBar(
            query = searchQuery,
            lang = lang,
            onQueryChange = { searchQuery = it }
        )

        if (filteredWorkers.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(Localization.t("Aranan kriterlere uygun çalışan bulunamadı.", lang), color = Color.Gray, fontSize = 14.sp)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(filteredWorkers) { worker ->
                    WorkerCard(
                        worker = worker,
                        lang = lang,
                        onAddYevmiye = {
                            workersList = workersList.map {
                                if (it.id == worker.id) it.copy(workDaysCount = it.workDaysCount + 1) else it
                            }.toMutableList()
                        }
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        AddWorkerDialog(
            lang = lang,
            onDismiss = { showAddDialog = false },
            onSave = { newWorker ->
                workersList.add(0, newWorker)
                showAddDialog = false
            }
        )
    }

    if (showExcelDialog) {
        WorkersExcelDialog(
            recordCount = filteredWorkers.size,
            lang = lang,
            onDismiss = { showExcelDialog = false }
        )
    }
}