package com.astrag.mobile.web.presentation.settings

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class SettingsUiState(
    val switching: Boolean = false,
    val deleting: Boolean = false,
    val showDeleteConfirm: Boolean = false,
    val statusMsg: String? = null,
    val statusIsError: Boolean = false
)

class SettingsViewModel {
    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    fun setSwitching(switching: Boolean) {
        _uiState.update { it.copy(switching = switching) }
    }

    fun setDeleting(deleting: Boolean) {
        _uiState.update { it.copy(deleting = deleting) }
    }

    fun setShowDeleteConfirm(show: Boolean) {
        _uiState.update { it.copy(showDeleteConfirm = show) }
    }

    fun setStatus(msg: String?, isError: Boolean = false) {
        _uiState.update { it.copy(statusMsg = msg, statusIsError = isError) }
    }
}
