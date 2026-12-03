package com.astrag.mobile.web.presentation.receipts

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import com.astrag.mobile.web.domain.model.Receipt
import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.domain.model.Employee
import com.astrag.mobile.web.domain.canSeeCrewReceipt

data class ReceiptsUiState(
    val receipts: List<Receipt> = emptyList(),
    val selectedCategory: String = "fuel",
    val showChart: Boolean = false,
    val showPaid: Boolean = false,
    val showAll: Boolean = true,
    val showScanDialog: Boolean = false,
    val showExportDialog: Boolean = false,
    val exportFormat: String? = null,
    val exportGeneral: Boolean = false,
    val selectedReceipt: Receipt? = null,
    val exportMessage: String? = null,
    val searchQuery: String = "",
    
    // Derived
    val filteredReceipts: List<Receipt> = emptyList()
)

class ReceiptsViewModel(
    private val currentUser: User
) {
    private var crew: List<Employee> = emptyList()
    private val _uiState = MutableStateFlow(ReceiptsUiState())
    val uiState: StateFlow<ReceiptsUiState> = _uiState.asStateFlow()

    fun updateReceipts(newReceipts: List<Receipt>, employees: List<Employee> = emptyList()) {
        crew = employees
        _uiState.update { state ->
            val updatedState = state.copy(receipts = newReceipts)
            updatedState.copy(filteredReceipts = filterReceiptsList(updatedState))
        }
    }

    fun selectCategory(category: String) {
        _uiState.update { state ->
            val updatedState = state.copy(selectedCategory = category, showAll = false)
            updatedState.copy(filteredReceipts = filterReceiptsList(updatedState))
        }
    }

    fun showAllReceipts() {
        _uiState.update { state ->
            val updated = state.copy(showAll = true)
            updated.copy(filteredReceipts = filterReceiptsList(updated))
        }
    }

    fun setShowChart(show: Boolean) {
        _uiState.update { state ->
            state.copy(showChart = show)
        }
    }

    fun setShowPaid(show: Boolean) {
        _uiState.update { state ->
            val updatedState = state.copy(showPaid = show, showAll = false)
            updatedState.copy(filteredReceipts = filterReceiptsList(updatedState))
        }
    }

    fun setShowScanDialog(show: Boolean) {
        _uiState.update { state ->
            state.copy(showScanDialog = show)
        }
    }

    fun setShowExportDialog(show: Boolean) {
        _uiState.update { state ->
            state.copy(showExportDialog = show)
        }
    }

    fun setExportFormat(format: String?) {
        _uiState.update { state ->
            state.copy(exportFormat = format)
        }
    }

    fun setExportGeneral(general: Boolean) {
        _uiState.update { state ->
            state.copy(exportGeneral = general)
        }
    }

    fun setSelectedReceipt(receipt: Receipt?) {
        _uiState.update { state ->
            state.copy(selectedReceipt = receipt)
        }
    }

    fun setExportMessage(message: String?) {
        _uiState.update { state ->
            state.copy(exportMessage = message)
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { state ->
            val updatedState = state.copy(searchQuery = query)
            updatedState.copy(filteredReceipts = filterReceiptsList(updatedState))
        }
    }

    private fun isOwnReceipt(r: Receipt): Boolean {
        return if (r.uploaderEmail.isNotBlank()) {
            r.uploaderEmail.equals(currentUser.email, ignoreCase = true)
        } else {
            // uploadedBy her zaman "Ad Soyad" birleşik yazılır (bkz. ReceiptScanDialog çağrısı) —
            // currentUser.name TEK BAŞINA sadece ad'dır, soyadsız kıyaslama hiçbir zaman eşleşmezdi.
            r.uploadedBy.equals("${currentUser.name} ${currentUser.surname}".trim(), ignoreCase = true)
        }
    }

    private fun filterReceiptsList(state: ReceiptsUiState): List<Receipt> {
        return state.receipts.filter { r ->
            (state.showAll || (r.category == state.selectedCategory && r.paid == state.showPaid)) &&
                    canSeeCrewReceipt(currentUser, r, crew) && (
                    state.searchQuery.isBlank() ||
                            r.vendor.contains(state.searchQuery, ignoreCase = true) ||
                            r.id.contains(state.searchQuery, ignoreCase = true) ||
                            r.employeeName.contains(state.searchQuery, ignoreCase = true) ||
                            r.uploadedBy.contains(state.searchQuery, ignoreCase = true)
                    )
        }
    }
}
