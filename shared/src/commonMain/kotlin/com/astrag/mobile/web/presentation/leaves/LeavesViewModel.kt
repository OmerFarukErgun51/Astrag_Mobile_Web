package com.astrag.mobile.web.presentation.leaves

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import com.astrag.mobile.web.domain.model.LeaveRequest
import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.domain.canSeeLeaveOf
import com.astrag.mobile.web.presentation.dashboard.components.currentDate

data class LeavesUiState(
    val requests: List<LeaveRequest> = emptyList(),
    val searchQuery: String = "",
    val calendarView: Boolean = false,
    val showAddDialog: Boolean = false,
    val showExcelDialog: Boolean = false,
    val exportMessage: String? = null,
    val rejectingRequest: LeaveRequest? = null,
    val editingLeaveRequest: LeaveRequest? = null,
    val activeLeaveWarning: Boolean = false,
    
    // Computed states
    val visibleRequests: List<LeaveRequest> = emptyList(),
    val filteredList: List<LeaveRequest> = emptyList(),
    val myRequests: List<LeaveRequest> = emptyList(),
    val teamRequests: List<LeaveRequest> = emptyList(),
    val teamCalendar: List<LeaveRequest> = emptyList(),
    val hasActiveLeave: Boolean = false
)

class LeavesViewModel(
    private val currentUser: User
) {
    private val _uiState = MutableStateFlow(LeavesUiState())
    val uiState: StateFlow<LeavesUiState> = _uiState.asStateFlow()

    fun updateRequests(newRequests: List<LeaveRequest>) {
        _uiState.update { state ->
            val updatedState = state.copy(requests = newRequests)
            computeDerivedState(updatedState)
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { state ->
            val updatedState = state.copy(searchQuery = query)
            computeDerivedState(updatedState)
        }
    }

    fun setCalendarView(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(calendarView = enabled)
        }
    }

    fun setShowAddDialog(show: Boolean) {
        _uiState.update { state ->
            state.copy(showAddDialog = show)
        }
    }

    fun setShowExcelDialog(show: Boolean) {
        _uiState.update { state ->
            state.copy(showExcelDialog = show)
        }
    }

    fun setExportMessage(message: String?) {
        _uiState.update { state ->
            state.copy(exportMessage = message)
        }
    }

    fun setRejectingRequest(request: LeaveRequest?) {
        _uiState.update { state ->
            state.copy(rejectingRequest = request)
        }
    }

    fun setEditingLeaveRequest(request: LeaveRequest?) {
        _uiState.update { state ->
            state.copy(editingLeaveRequest = request)
        }
    }

    fun setActiveLeaveWarning(warning: Boolean) {
        _uiState.update { state ->
            state.copy(activeLeaveWarning = warning)
        }
    }

    private fun isMine(r: LeaveRequest): Boolean {
        return if (r.workerEmail.isNotBlank()) {
            r.workerEmail.equals(currentUser.email, ignoreCase = true)
        } else {
            // workerName her zaman "Ad Soyad" birleşik yazılır (bkz. LeavesRequestDialog) —
            // currentUser.name TEK BAŞINA sadece ad'dır, soyadsız kıyaslama hiçbir zaman eşleşmezdi.
            r.workerName.equals("${currentUser.name} ${currentUser.surname}".trim(), ignoreCase = true)
        }
    }

    private fun computeDerivedState(state: LeavesUiState): LeavesUiState {
        val today = currentDate()
        val todayStr = dateKey(today.first, today.second, today.third)

        val visible = state.requests.filter { request ->
            canSeeLeaveOf(currentUser.role, request.role, isOwn = isMine(request))
        }

        val filtered = visible.filter { request ->
            request.reason.contains(state.searchQuery, ignoreCase = true) ||
                    request.workerName.contains(state.searchQuery, ignoreCase = true)
        }

        val showMySection = currentUser.role != "manager"
        val myReqs = if (showMySection) filtered.filter { isMine(it) } else emptyList()
        val teamReqs = if (showMySection) filtered.filter { !isMine(it) } else filtered
        val teamCal = visible.filter { !isMine(it) }

        val activeLeave = state.requests.any {
            isMine(it) &&
                    (it.status == "pending" || it.status == "approved") &&
                    it.endDate >= todayStr
        }

        return state.copy(
            visibleRequests = visible,
            filteredList = filtered,
            myRequests = myReqs,
            teamRequests = teamReqs,
            teamCalendar = teamCal,
            hasActiveLeave = activeLeave
        )
    }
}

private fun dateKey(y: Int, m: Int, d: Int): String {
    val mm = if (m < 10) "0$m" else "$m"
    val dd = if (d < 10) "0$d" else "$d"
    return "$y-$mm-$dd"
}
