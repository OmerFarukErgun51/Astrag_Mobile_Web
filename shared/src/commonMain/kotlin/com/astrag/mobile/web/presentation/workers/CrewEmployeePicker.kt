package com.astrag.mobile.web.presentation.workers

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.astrag.mobile.web.data.rememberPersonnelRepository
import com.astrag.mobile.web.domain.*
import com.astrag.mobile.web.domain.model.*

class CrewState {
    var employees by mutableStateOf(emptyList<Employee>())
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
}

@Composable
fun rememberWorkerRecords(user: User): CrewState {
    val repository = rememberPersonnelRepository()
    val state = remember(user.email, user.workspaceId, user.role) { CrewState() }
    DisposableEffect(user.email, user.workspaceId, user.role, user.isActive, user.approvedWorkspaceIds) {
        state.employees = emptyList(); state.error = null; state.loading = user.role in setOf("foreman", "engineer", "hr")
        val stop = if (state.loading) repository.observeEmployees(user, { employees ->
            state.employees = employees.filter { canReadPersonnel(user, it) && user.workspaceId in it.assignedWorkspaceIds }
            state.loading = false
        }, { state.error = it; state.loading = false; state.employees = emptyList() }) else ({})
        onDispose { stop() }
    }
    return state
}

@Composable
fun CrewEmployeePicker(title: String, crew: CrewState, onChoose: (Employee) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) }, text = {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when {
                crew.loading -> CircularProgressIndicator()
                crew.error != null -> Text(crew.error.orEmpty(), color = MaterialTheme.colorScheme.error)
                crew.employees.none { !it.archived } -> Text("Seçili şantiyede işlem yapabileceğiniz aktif işçi bulunmuyor. İşçi kaydını ve ekip atamasını kontrol edin.")
                else -> crew.employees.filter { !it.archived }.sortedBy { it.fullName.lowercase() }.forEach { employee ->
                    OutlinedButton(onClick = { onChoose(employee) }, modifier = Modifier.fillMaxWidth()) {
                        Text("${employee.fullName}\n${employee.jobTitle.ifBlank { "İşçi" }} · ${employee.id}")
                    }
                }
            }
        }
    }, confirmButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } })
}
