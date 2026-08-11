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
        // ADIM 4: herkes TÜM şantiyelerin adını görür (liste seviyesinde artık üyelik filtresi yok).
        // Erişim kontrolü artık tıklama anında yapılır — bkz. WorkspacesScreen.kt'deki onSelect gate'i.
        // Böylece bir şantiyeye üye olmayan biri o şantiyenin detayını (WorkspaceDetailCatalog) hiçbir
        // zaman açamaz; adı görünür ama içeriği açılmaz.
        val visible = state.workspaces

        val active = state.selectedWorkspaceForDetail?.let { sel ->
            visible.firstOrNull { it.id == sel.id }
        }

        return state.copy(
            visibleWorkspaces = visible,
            activeWorkspace = active
        )
    }
}
