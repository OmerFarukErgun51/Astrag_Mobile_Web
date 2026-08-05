package com.astrag.mobile.web.presentation.leaves

import com.astrag.mobile.web.domain.model.LeaveRequest

private const val LEAVE_ID_PREFIX = "IZN-"

/**
 * Sıradaki benzersiz izin kimliğini üretir (ör. "IZN-00001").
 */
fun nextLeaveId(existing: List<LeaveRequest>): String {
    val maxNum = existing
        .mapNotNull { it.id.removePrefix(LEAVE_ID_PREFIX).toIntOrNull() }
        .maxOrNull() ?: 0
    return LEAVE_ID_PREFIX + (maxNum + 1).toString().padStart(5, '0')
}
