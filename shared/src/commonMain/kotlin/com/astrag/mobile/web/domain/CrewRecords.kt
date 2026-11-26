package com.astrag.mobile.web.domain

import com.astrag.mobile.web.domain.model.*

fun isCurrentCrewMember(user: User, employee: Employee): Boolean =
    user.role == "foreman" && canReadPersonnel(user, employee) && user.workspaceId in employee.assignedWorkspaceIds

fun canRecordForEmployee(user: User, employee: Employee): Boolean =
    user.role in setOf("foreman", "engineer", "hr") && canReadPersonnel(user, employee) &&
        user.workspaceId in employee.assignedWorkspaceIds && !employee.archived

fun isPersonalLeave(user: User, leave: LeaveRequest): Boolean = leave.employeeId.isBlank() &&
    if (leave.workerEmail.isNotBlank()) leave.workerEmail.equals(user.email, true)
    else leave.workerName.equals("${user.name} ${user.surname}".trim(), true)

fun leaveContactEmail(leave: LeaveRequest): String =
    if (leave.employeeId.isNotBlank()) leave.recordedByEmail else leave.workerEmail

fun canSeeCrewLeave(user: User, leave: LeaveRequest, crew: List<Employee>): Boolean =
    if (leave.employeeId.isBlank()) canSeeLeaveOf(user.role, leave.role, isPersonalLeave(user, leave))
    else if (user.role == "foreman") crew.any { it.id == leave.employeeId && isCurrentCrewMember(user, it) }
    else canSeeLeaveOf(user.role, "worker", false)

fun canEditCrewLeave(user: User, leave: LeaveRequest, crew: List<Employee>): Boolean =
    leave.status in setOf("approved", "pending") && canDecideCrewLeave(user, leave, crew)

fun canDecideCrewLeave(user: User, leave: LeaveRequest, crew: List<Employee>): Boolean =
    leave.employeeId.isNotBlank() && roleLevel(user.role) >= roleLevel(leave.decidedByRole) &&
        crew.any { it.id == leave.employeeId && canRecordForEmployee(user, it) }

fun approvedCrewLeave(user: User, employee: Employee, draft: LeaveRequest, now: Long): LeaveRequest {
    require(canRecordForEmployee(user, employee))
    return draft.copy(employeeId = employee.id, workerName = employee.fullName, workerEmail = "", role = "worker",
        recordedByEmail = user.email.lowercase(), recordedByName = "${user.name} ${user.surname}".trim(),
        status = "approved", decidedBy = "${user.name} ${user.surname}".trim(), decidedByEmail = user.email.lowercase(),
        decidedByRole = user.role, decidedAt = now, rejectionReason = "")
}

fun canSeeCrewReceipt(user: User, receipt: Receipt, crew: List<Employee>): Boolean =
    if (user.role in setOf("boss", "manager", "hr", "engineer")) true
    else if (receipt.employeeId.isNotBlank()) crew.any { it.id == receipt.employeeId && isCurrentCrewMember(user, it) }
    else if (receipt.uploaderEmail.isNotBlank()) receipt.uploaderEmail.equals(user.email, true)
    else receipt.uploadedBy.equals("${user.name} ${user.surname}".trim(), true)

fun canEditCrewReceipt(user: User, receipt: Receipt, crew: List<Employee>): Boolean = !receipt.paid &&
    ((receipt.employeeId.isBlank() && (user.role in setOf("boss", "manager") || user.isAdmin)) ||
        (receipt.uploaderEmail.equals(user.email, true) && (receipt.employeeId.isBlank() ||
            crew.any { it.id == receipt.employeeId && canRecordForEmployee(user, it) })))

fun overlapsWorkerLeave(existing: List<LeaveRequest>, start: String, end: String): Boolean =
    existing.any { it.status in setOf("pending", "approved") && it.startDate <= end && it.endDate >= start }
