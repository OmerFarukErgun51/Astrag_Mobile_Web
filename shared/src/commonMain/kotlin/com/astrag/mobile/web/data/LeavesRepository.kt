package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import com.astrag.mobile.web.domain.model.LeaveRequest

class LeavesRepository(
    val saveLeave: (workspaceId: String, leave: LeaveRequest, onDone: (Boolean, String?) -> Unit) -> Unit,
    val observeLeaves: (workspaceId: String, onLeaves: (List<LeaveRequest>) -> Unit) -> Unit,
    val deleteLeave: (workspaceId: String, id: String, onDone: (Boolean, String?) -> Unit) -> Unit
)

@Composable
expect fun rememberLeavesRepository(): LeavesRepository
