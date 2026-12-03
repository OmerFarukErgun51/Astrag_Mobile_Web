package com.astrag.mobile.web.domain

import com.astrag.mobile.web.domain.model.Employee
import com.astrag.mobile.web.domain.model.Receipt
import com.astrag.mobile.web.domain.model.User

/** The caller supplies receipts from the selected site, already scoped by Firestore. */
fun visibleReceiptHistory(user: User?, receipts: List<Receipt>, crew: List<Employee> = emptyList()): List<Receipt> {
    if (user == null || !user.isActive || user.workspaceId.isBlank() || user.workspaceStatus != "approved") return emptyList()
    if (user.role !in setOf("boss", "manager", "hr", "engineer", "foreman")) return emptyList()
    if (user.role != "boss" && user.workspaceId !in personnelWorkspaceIds(user)) return emptyList()

    // Financial records remain part of the site archive when their uploader leaves.
    // Authorized supervisors need that archive even if they joined after the receipt was filed.
    val cutoff = if (user.role in setOf("boss", "manager", "hr", "engineer")) 0L else workspaceJoinCutoff(user)
    return receipts.filter { it.createdAt >= cutoff && canSeeCrewReceipt(user, it, crew) }
}
