package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import com.astrag.mobile.web.domain.model.LeaveRequest

class LeavesRepository(
    val saveLeave: (leave: LeaveRequest, onDone: (Boolean, String?) -> Unit) -> Unit,
    val observeLeaves: (onLeaves: (List<LeaveRequest>) -> Unit) -> Unit,
    val deleteLeave: (id: String, onDone: (Boolean, String?) -> Unit) -> Unit
)

@Composable
expect fun rememberLeavesRepository(): LeavesRepository
