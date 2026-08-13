package com.astrag.mobile.web.presentation.workspace

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import com.astrag.mobile.web.domain.model.Workspace
import com.astrag.mobile.web.domain.model.User

data class WorkspacesUiState(
    val workspaces: List<Workspace> = emptyList(),
    val selectedWorkspaceForDetail: Workspace? = null,
    
    // Derived
    val visibleWorkspaces: List<Workspace> = emptyList(),
    val activeWorkspace: Workspace? = null
)

class WorkspacesViewModel(
    private val currentUser: User
) {
    private val _uiState = MutableStateFlow(WorkspacesUiState())
    val uiState: StateFlow<WorkspacesUiState> = _uiState.asStateFlow()

    fun updateWorkspaces(newWorkspaces: List<Workspace>) {
        _uiState.update { state ->
            val updatedState = state.copy(workspaces = newWorkspaces)
            computeDerivedState(updatedState)
        }
    }

    fun selectWorkspaceForDetail(workspace: Workspace?) {
        _uiState.update { state ->
            val updatedState = state.copy(selectedWorkspaceForDetail = workspace)
            computeDerivedState(updatedState)
        }
    }

    private fun computeDerivedState(state: WorkspacesUiState): WorkspacesUiState {
        // Müdür/Yönetici/İK TÜM şantiyelerin adını görür (şirket geneli yönetim için gerekli).
        // Diğer roller (Mühendis, Formen, İşçi) yalnız KENDİ üye olduğu (onaylı ya da onay
        // bekleyen) şantiye(ler)i görür — başka şantiyelerin varlığından bile haberdar olmaz.
        val visible = if (currentUser.role == "boss" || currentUser.role == "manager" || currentUser.role == "hr") {
            state.workspaces
        } else {
            val myIds = currentUser.workspaceIds.split(",").filter { it.isNotBlank() }.toSet()
            state.workspaces.filter { it.id in myIds }
        }

        val active = state.selectedWorkspaceForDetail?.let { sel ->
            visible.firstOrNull { it.id == sel.id }
        }

        return state.copy(
            visibleWorkspaces = visible,
            activeWorkspace = active
        )
    }
}
